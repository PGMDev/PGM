package tc.oc.pgm.shops;

import static tc.oc.pgm.util.nms.NMSHacks.NMS_HACKS;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.jetbrains.annotations.Nullable;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.api.match.MatchScope;
import tc.oc.pgm.api.match.Tickable;
import tc.oc.pgm.api.player.MatchPlayer;
import tc.oc.pgm.api.player.event.ObserverInteractEvent;
import tc.oc.pgm.api.time.Tick;
import tc.oc.pgm.entity.FrozenEntity;
import tc.oc.pgm.events.ListenerScope;
import tc.oc.pgm.shops.menu.ShopMenu;

@ListenerScope(MatchScope.LOADED)
public class ShopMatchModule implements MatchModule, Tickable, Listener {

  private static final long REMOVED_RESPAWN_TICKS = 20;

  private final Match match;
  private final Set<ShopKeeper> shopKeepers;
  private final List<SpawnedKeeper> spawned = new ArrayList<>();

  public ShopMatchModule(Match match, Set<ShopKeeper> shopKeepers) {
    this.match = match;
    this.shopKeepers = shopKeepers;
  }

  @Override
  public void load() {
    for (ShopKeeper keeper : shopKeepers) {
      Location location = keeper.getLocation(match);
      location.getWorld().getChunkAt(location); // Load chunk

      // Keep the location, as the provider may return a different one (or none) next time
      SpawnedKeeper spawnedKeeper = new SpawnedKeeper(keeper, location);
      spawnedKeeper.load();
      spawned.add(spawnedKeeper);
    }
  }

  @Override
  public void tick(Match match, Tick tick) {
    for (SpawnedKeeper keeper : spawned) {
      keeper.tick(tick);
    }
  }

  @Override
  public void unload() {
    for (SpawnedKeeper keeper : spawned) {
      keeper.frozen.remove();
    }
    spawned.clear();
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onChunkUnload(ChunkUnloadEvent event) {
    for (SpawnedKeeper keeper : spawned) {
      keeper.frozen.unload(event.getChunk());
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onClickShopKeeper(PlayerInteractEntityEvent event) {
    if (event.getRightClicked() == null) return;

    MatchPlayer player = match.getPlayer(event.getPlayer());
    if (player == null) return;

    Shop shop = getShopFromEntity(event.getRightClicked());
    if (shop != null) {
      new ShopMenu(shop, player);
      event.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  public void onClickShopKeeper(ObserverInteractEvent event) {
    if (getShopFromEntity(event.getClickedEntity()) != null) {
      event.setCancelled(true);
    }
  }

  @Nullable
  private Shop getShopFromEntity(@Nullable Entity entity) {
    if (entity == null) return null;
    for (SpawnedKeeper spawnedKeeper : spawned) {
      if (spawnedKeeper.frozen.is(entity)) return spawnedKeeper.keeper.getShop();
    }
    return null;
  }

  /** Remove a shopkeeper for the rest of the match, instead of letting it respawn. */
  public void removeKeeper(Entity entity) {
    spawned.removeIf(keeper -> {
      if (!keeper.frozen.is(entity)) return false;
      keeper.frozen.remove();
      return true;
    });
  }

  private class SpawnedKeeper {
    private final ShopKeeper keeper;
    private final Location location;
    private final FrozenEntity frozen = new FrozenEntity();

    private Function<Location, Entity> spawner;
    private long spawnAtTick;
    private boolean disabled;

    private SpawnedKeeper(ShopKeeper keeper, Location location) {
      this.keeper = keeper;
      this.location = location;
      this.spawner = keeper::spawn;
    }

    private void load() {
      Entity entity = frozen.spawn(location, spawner);
      if (entity == null) return;

      // Respawn the same entity, as vanilla randomizes some mobs each time they spawn
      Function<Location, Entity> copy = NMS_HACKS.copyEntity(entity);
      if (copy != null) spawner = copy;
    }

    private void spawn() {
      frozen.spawn(location, spawner);
    }

    private void tick(Tick tick) {
      if (disabled) return;

      boolean wasSpawned = frozen.isSpawned();
      FrozenEntity.Status status = frozen.tick();
      if (status == FrozenEntity.Status.ALIVE) return;

      if (wasSpawned && status == FrozenEntity.Status.REMOVED) {
        spawnAtTick = tick.tick + REMOVED_RESPAWN_TICKS;
      }
      if (tick.tick < spawnAtTick) return;

      try {
        spawn();
      } catch (RuntimeException e) {
        disabled = true;
        String message = "Shopkeeper for '" + keeper.getShop().getId() + "' could not be respawned";
        match.getLogger().log(Level.SEVERE, message, e);
      }
    }
  }
}
