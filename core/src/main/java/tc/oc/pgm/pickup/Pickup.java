package tc.oc.pgm.pickup;

import static tc.oc.pgm.util.bukkit.Effects.EFFECTS;
import static tc.oc.pgm.util.nms.NMSHacks.NMS_HACKS;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.feature.Feature;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.player.MatchPlayer;
import tc.oc.pgm.api.time.Tick;
import tc.oc.pgm.entity.FrozenEntity;
import tc.oc.pgm.filters.query.PlayerQuery;
import tc.oc.pgm.util.TimeUtils;
import tc.oc.pgm.util.VectorUtils;
import tc.oc.pgm.util.bukkit.Effects.PickupEffect;

@NullMarked
public class Pickup implements Feature<PickupDefinition> {

  private static final double PICKUP_RADIUS = 0.5;
  private static final double BOX_TO_SPHERE = 0.5;
  private static final long MIN_REMOVED_TICKS = 20;

  private final Match match;
  private final PickupDefinition definition;
  private final Map<UUID, Long> cooldowns = new HashMap<>();
  private final FrozenEntity frozen = new FrozenEntity();

  private @Nullable Location location;
  private @Nullable Long spawnAtTick;
  private boolean disabled;

  public Pickup(Match match, PickupDefinition definition) {
    this.match = match;
    this.definition = definition;
    this.spawnAtTick = 0L;
  }

  @Override
  public @Nullable String getId() {
    return definition.getId();
  }

  @Override
  public PickupDefinition getDefinition() {
    return definition;
  }

  private void spawn() {
    if (location == null) location = definition.getRegion().getRandomLoc(match);

    Entity entity = frozen.spawn(location, definition.getAppearance()::spawn);
    if (entity == null) return;
    NMS_HACKS.setupPickup(entity);

    if (definition.getName() != null) {
      entity.setCustomName(definition.getName());
      entity.setCustomNameVisible(true);
    }

    this.spawnAtTick = null;
    playEffects(entity, PickupEffect.SPAWN);
  }

  private void despawn(boolean effects, @Nullable Long spawnAt) {
    Entity entity = frozen.getEntity();
    if (entity != null && effects) playEffects(entity, PickupEffect.DESPAWN);
    frozen.remove();
    this.location = null;
    this.spawnAtTick = spawnAt;
  }

  private String describe() {
    String id = definition.getId() != null ? definition.getId() : definition.getName();
    return id == null ? "Pickup" : "Pickup '" + id + "'";
  }

  private @Nullable Long respawnTick(long minDelay) {
    Duration respawn = definition.getRespawn();
    if (TimeUtils.isInfinite(respawn)) return null;
    return match.getTick().tick + Math.max(minDelay, TimeUtils.toTicks(respawn));
  }

  private void playEffects(Entity entity, PickupEffect effect) {
    if (definition.hasEffects()) EFFECTS.pickupEffect(entity, effect);
    if (definition.hasSounds()) match.playSound(effect.sound(), entity.getLocation());
  }

  void tick(Tick tick) {
    if (disabled) return;

    if (frozen.isSpawned()) {
      switch (frozen.tick()) {
        case ALIVE -> {
          if (!isSpawnAllowed()) despawn(true, tick.tick);
        }
        case REMOVED -> {
          // One-time pickups still come back, as nobody collected them
          Long respawnAt = respawnTick(MIN_REMOVED_TICKS);
          spawnAtTick = respawnAt != null ? respawnAt : tick.tick + MIN_REMOVED_TICKS;
        }
        default -> spawnAtTick = tick.tick;
      }
    } else if (spawnAtTick != null && tick.tick >= spawnAtTick && isSpawnAllowed()) {
      try {
        spawn();
      } catch (RuntimeException e) {
        disabled = true;
        frozen.remove();
        match.getLogger().log(Level.SEVERE, describe() + " could not be spawned", e);
      }
    }
  }

  private boolean isSpawnAllowed() {
    return definition.getSpawnFilter().query(match).isAllowed();
  }

  void onChunkUnload(Chunk chunk) {
    if (frozen.unload(chunk)) spawnAtTick = match.getTick().tick;
  }

  boolean canPickup(MatchPlayer player, Location from, Location to) {
    Entity entity = frozen.getEntity();
    return entity != null
        && player.canInteract()
        && !isOnCooldown(player.getId())
        && isMovementInEntityRange(player, from, to, entity)
        && definition.getPickupFilter().query(new PlayerQuery(null, player, to)).isAllowed();
  }

  private boolean isMovementInEntityRange(
      MatchPlayer player, Location from, Location to, Entity entity) {
    if (from.getWorld() == null || to.getWorld() == null) return false;
    if (!from.getWorld().equals(entity.getWorld()) || !to.getWorld().equals(entity.getWorld())) {
      return false;
    }

    Vector center = NMS_HACKS.getBoundingBoxCenter(entity);
    Vector size = NMS_HACKS.getBoundingBoxSize(entity);
    double radius = size.clone().multiply(BOX_TO_SPHERE).length() + PICKUP_RADIUS;
    if (VectorUtils.segmentIntersectsSphere(from, to, center, radius)) return true;

    // The sphere is only checked against the feet, so pickups above them may be touched but missed
    Vector playerSize = NMS_HACKS.getBoundingBoxSize(player.getBukkit());
    Vector playerCenter = to.toVector().add(new Vector(0, playerSize.getY() / 2, 0));
    return VectorUtils.boxesIntersect(playerCenter, playerSize, center, size);
  }

  void pickup(MatchPlayer player) {
    Entity entity = frozen.getEntity();
    if (entity == null) return;

    long now = match.getTick().tick;
    cooldowns.values().removeIf(until -> until <= now);
    cooldowns.put(player.getId(), now + TimeUtils.toTicks(definition.getCooldown()));

    if (definition.getRespawn().isZero()) {
      playEffects(entity, PickupEffect.PICKUP);
    } else {
      despawn(true, respawnTick(0));
    }

    player.applyKit(definition.getKit(), false);
  }

  boolean isEntity(Entity entity) {
    return frozen.is(entity);
  }

  private boolean isOnCooldown(UUID uuid) {
    Long until = cooldowns.get(uuid);
    return until != null && until > match.getTick().tick;
  }

  void unload() {
    despawn(false, null);
    cooldowns.clear();
  }
}
