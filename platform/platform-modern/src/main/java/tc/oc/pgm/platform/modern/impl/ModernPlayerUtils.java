package tc.oc.pgm.platform.modern.impl;

import static tc.oc.pgm.util.platform.Supports.Variant.PAPER;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.apache.commons.lang3.tuple.MutablePair;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.util.Vector;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;
import tc.oc.pgm.platform.modern.material.ModernBlockData;
import tc.oc.pgm.platform.modern.packets.PacketManipulations;
import tc.oc.pgm.util.block.BlockVectorSet;
import tc.oc.pgm.util.block.BlockVectors;
import tc.oc.pgm.util.block.RayBlockIntersection;
import tc.oc.pgm.util.material.BlockMaterialData;
import tc.oc.pgm.util.nms.PlayerUtils;
import tc.oc.pgm.util.platform.Supports;
import tc.oc.pgm.util.skin.Skin;

@Supports(value = PAPER, minVersion = "1.21.11")
public class ModernPlayerUtils implements PlayerUtils {

  private static final FixedMetadataValue TRUE = new FixedMetadataValue(PGM.get(), true);

  @Override
  public boolean teleportRelative(
      Player player,
      Vector deltaPos,
      float deltaYaw,
      float deltaPitch,
      PlayerTeleportEvent.TeleportCause cause) {
    Location result = player.getLocation().clone().add(deltaPos);
    result.setYaw(result.getYaw() + deltaYaw);
    result.setPitch(result.getPitch() + deltaPitch);
    return player.teleport(result, cause);
  }

  @Override
  public Skin getPlayerSkin(Player player) {
    CraftPlayer craftPlayer = (CraftPlayer) player;
    return getProfileSkin(craftPlayer.getProfile());
  }

  @Override
  public String getPlayerName(UUID uuid) {
    return Optional.of(MinecraftServer.getServer().services().nameToIdCache())
        .flatMap(c -> c.get(uuid).map(NameAndId::name))
        .orElse(null);
  }

  @Override
  public void setAbsorption(LivingEntity entity, double health) {
    entity.setAbsorptionAmount(Math.max(0, health));
  }

  @Override
  public double getAbsorption(LivingEntity entity) {
    return entity.getAbsorptionAmount();
  }

  private final Identifier ABSORPTION_CAP =
      Identifier.fromNamespaceAndPath("pgm", "custom_absorption_cap");

  @Override
  public void setAbsorptionCap(Player player, double cap) {
    var nmsPlayer = ((CraftPlayer) player).getHandle();
    var attr = nmsPlayer.getAttributes().getInstance(Attributes.MAX_ABSORPTION);
    if (attr == null) return;
    if (cap > 0) {
      attr.addOrUpdateTransientModifier(
          new AttributeModifier(ABSORPTION_CAP, cap, AttributeModifier.Operation.ADD_VALUE));
    } else {
      attr.removeModifier(ABSORPTION_CAP);
    }
  }

  private final Identifier ABSORPTION_ADDITION =
      Identifier.fromNamespaceAndPath("pgm", "absorption_addition");

  @Override
  public void setAbsorptionAfterAddition(Player player, double health, int amplifier) {
    var nmsPlayer = ((CraftPlayer) player).getHandle();
    var attr = nmsPlayer.getAttributes().getInstance(Attributes.MAX_ABSORPTION);
    if (attr == null) return;
    // Adding the effect only raises absorption to a minimum, so it can be set ahead of time.
    // The effect is yet to raise the cap though, so make room for it in the meantime.
    attr.addOrUpdateTransientModifier(
        new AttributeModifier(ABSORPTION_ADDITION, health, AttributeModifier.Operation.ADD_VALUE));
    setAbsorption(player, health);
    attr.removeModifier(ABSORPTION_ADDITION);
  }

  @Override
  public void setAbsorptionAfterRemoval(LivingEntity entity, double health, int amplifier) {
    // Removing the effect only lowers the cap, it doesn't subtract any absorption
    setAbsorption(entity, health);
  }

  @Override
  public void showInvisibles(Player player, boolean showInvisible) {
    if (updateMetadata(player, showInvisible, PacketManipulations.SHOW_INVISIBLE_KEY)) {
      // Refresh all seen entities' metadata
      var nmsPlayer = ((CraftPlayer) player).getHandle();
      ServerLevel world = nmsPlayer.level();
      var entityMap = world.getChunkSource().chunkMap.entityMap;

      for (var entity : world.players()) {
        if (entity.isInvisible() && player.canSee(entity.getBukkitEntity())) {
          var trackedEntity = entityMap.get(entity.getId());
          if (trackedEntity != null && trackedEntity.seenBy.contains(nmsPlayer.connection)) {
            entity.refreshEntityData(nmsPlayer);
          }
        }
      }
    }
  }

  @Override
  public void setAffectsSpawning(Player player, boolean affectsSpawning) {
    player.setAffectsSpawning(affectsSpawning);
  }

  @Override
  public void setCollidesWithEntities(Player player, boolean collides) {
    player.setCollidable(collides);
  }

  private final Identifier KB_REDUCT =
      Identifier.fromNamespaceAndPath("pgm", "custom_kb_reduction");

  @Override
  public void setKnockbackReduction(Player player, float reduction) {
    // Use NMS to have access to addOrUpdateTransientModifier
    var nmsPlayer = ((CraftPlayer) player).getHandle();
    var attr = nmsPlayer.getAttributes().getInstance(Attributes.KNOCKBACK_RESISTANCE);
    if (attr == null) return;
    attr.addOrUpdateTransientModifier(
        new AttributeModifier(KB_REDUCT, reduction, AttributeModifier.Operation.ADD_VALUE));
  }

  @Override
  public float getKnockbackReduction(Player player) {
    var attr = player.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
    return attr != null ? (float) attr.getValue() : 0;
  }

  @Override
  public void clearArrowsInPlayer(Player player) {
    player.setArrowsInBody(0);
  }

  @Override
  public int getPing(Player player) {
    return player.getPing();
  }

  @Override
  public void setPotionParticles(Player player, boolean enabled) {
    if (updateMetadata(player, !enabled, PacketManipulations.HIDE_PARTICLES_KEY)) {
      var nmsPlayer = ((CraftPlayer) player).getHandle();
      if (!nmsPlayer.getActiveEffects().isEmpty()) {
        nmsPlayer.effectsDirty = true;
      }
    }
  }

  @Override
  public RayBlockIntersection getTargetedBlock(Player player) {
    var attr = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
    double range = attr == null ? 3.5 : attr.getValue();
    var result = player.rayTraceBlocks(range);
    if (result != null) {
      return new RayBlockIntersection(
          result.getHitBlock(), result.getHitBlockFace(), result.getHitPosition());
    } else {
      return null;
    }
  }

  private boolean updateMetadata(Player player, boolean set, String key) {
    if (player.hasMetadata(key) == set) return false;

    if (set) player.setMetadata(key, TRUE);
    else player.removeMetadata(key, PGM.get());
    return true;
  }

  @Override
  public boolean willBeOnline(Player player) {
    return player.isConnected();
  }

  @Override
  public void sendMultiBlockPacket(
      Player player, BlockVectorSet positions, @Nullable BlockMaterialData data) {
    LongSet set = positions.getLongSet();
    BlockData toSend = data instanceof ModernBlockData modern ? modern.getBlock() : null;

    // A no-allocation implementation of a transform from BlockVectorSet to Map<Position, BlockData>
    player.sendMultiBlockChange(new AbstractMap<Location, BlockData>() {
      @Override
      public @NonNull Set<Entry<Location, BlockData>> entrySet() {
        return new AbstractSet<>() {
          @Override
          public @NonNull Iterator<Entry<Location, BlockData>> iterator() {
            return new Iterator<>() {
              private final LongIterator iterator = set.iterator();
              private final Location cachedLoc = player.getLocation();
              private final Map.Entry<Location, BlockData> cachedEntry =
                  new MutablePair<>(cachedLoc, toSend);

              @Override
              public boolean hasNext() {
                return iterator.hasNext();
              }

              @Override
              public Entry<Location, BlockData> next() {
                BlockVectors.decodeInto(iterator.nextLong(), cachedLoc);
                if (toSend == null) cachedEntry.setValue(cachedLoc.getBlock().getBlockData());
                return cachedEntry;
              }
            };
          }

          @Override
          public int size() {
            return set.size();
          }
        };
      }
    });
  }

  public static Skin getProfileSkin(GameProfile profile) {
    for (Property property : profile.properties().get("textures")) {
      return new Skin(property.value(), property.signature());
    }
    return Skin.EMPTY;
  }

  public static GameProfile makeProfile(UUID uuid, String name, Skin skin) {
    var propertyMap = PropertyMap.EMPTY;
    if (skin != null && !skin.isEmpty()) {
      var prop = new Property("textures", skin.data(), skin.signature());
      propertyMap = new PropertyMap(ImmutableMultimap.of("textures", prop));
    }
    return new GameProfile(uuid, name, propertyMap);
  }
}
