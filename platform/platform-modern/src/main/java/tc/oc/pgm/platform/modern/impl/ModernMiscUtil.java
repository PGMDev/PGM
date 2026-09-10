package tc.oc.pgm.platform.modern.impl;

import static tc.oc.pgm.util.platform.Supports.Variant.PAPER;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.world.PaperWorldLoader;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.bukkit.Bukkit;
import org.bukkit.ExplosionResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Team;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.platform.modern.material.ModernBlockMaterialData;
import tc.oc.pgm.util.DataVersions;
import tc.oc.pgm.util.bukkit.MiscUtils;
import tc.oc.pgm.util.material.BlockMaterialData;
import tc.oc.pgm.util.platform.Supports;

@Supports(value = PAPER, minVersion = "1.21.11")
public class ModernMiscUtil implements MiscUtils {
  @Override
  public EventException createEventException(Throwable cause, Event event) {
    return new EventException(cause);
  }

  @Override
  public void createExplosion(Entity source, float power, boolean fire, boolean destroy) {
    source.getWorld().createExplosion(source, source.getLocation(), power, fire, destroy);
  }

  @Override
  @SuppressWarnings({"removal", "UnstableApiUsage"})
  public PlayerDeathEvent createDeathEvent(
      Player player, EntityDamageEvent.DamageCause dmg, List<ItemStack> drops, String msg) {
    return new PlayerDeathEvent(
        player, DamageSource.builder(DamageType.GENERIC_KILL).build(), drops, 0, msg);
  }

  @Override
  public EntityChangeBlockEvent createEntityChangeBlockEvent(
      Player player, Block block, BlockMaterialData md) {
    return new EntityChangeBlockEvent(player, block, ((ModernBlockMaterialData) md).getBlock());
  }

  @Override
  public int getDurationTicks(EntityCombustEvent event) {
    // Seconds to ticks
    return (int) (event.getDuration() * 20);
  }

  @Override
  public ThrownPotion spawnPotion(Location loc, ItemStack item) {
    return loc.getWorld().spawn(loc, ThrownPotion.class, potion -> potion.setItem(item));
  }

  @Override
  public double getArrowDamage(Arrow arrow) {
    return arrow.getDamage();
  }

  @Override
  public int getWorldDataVersion(Path levelDat) {
    // Constant from LevelStorageSource, sounds way too high (104mb) but better than unbounded
    long MAX_HEAP = 104857600L;
    try {
      var root = NbtIo.readCompressed(levelDat, NbtAccounter.create(MAX_HEAP));
      return NbtUtils.getDataVersion(root.getCompoundOrEmpty("Data"), DataVersions.LEGACY);
    } catch (Throwable ignored) {
      // In case we cannot read the level.dat file, return a constant
      return DataVersions.LEGACY;
    }
  }

  @Override
  public List<File> getWorldDirectories() {
    var console = ((CraftServer) Bukkit.getServer()).getServer();
    // Probe a non-existent dimension to get the dimension root folder
    var dummyKey = PaperWorldLoader.dimensionKey(new NamespacedKey("pgm", "dummy"));
    var dimensionRoot =
        console.storageSource.getDimensionPath(dummyKey).getParent().toFile();
    return List.of(dimensionRoot, Bukkit.getWorldContainer());
  }

  @Override
  public Key getSoundKey(String name) {
    // From Paper, most reliable option
    try {
      Sound sound = (Sound) Sound.class.getField(name).get(null);
      return Registry.SOUND_EVENT.getKey(sound);
    } catch (IllegalAccessException | NoSuchFieldException e) {
      throw new RuntimeException(e);
    }
  }

  @Override
  public void initScoreboardTeam(Team team, NamedTextColor color) {
    team.color(color);
    team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
  }

  @Override
  public boolean isPowerEnchanted(Projectile proj) {
    if (proj instanceof AbstractArrow arrow) {
      // We can leverage the used weapon data to determine if the arrow was shot from a power bow
      var weapon = arrow.getWeapon();
      return weapon != null && weapon.containsEnchantment(Enchantment.POWER);
    }
    return false;
  }

  @Override
  public boolean isDestructiveExplosion(Event ev) {
    ExplosionResult result = switch (ev) {
      case BlockExplodeEvent explodeEvent -> explodeEvent.getExplosionResult();
      case EntityExplodeEvent explodeEvent -> explodeEvent.getExplosionResult();
      default -> null;
    };

    return result == ExplosionResult.DESTROY || result == ExplosionResult.DESTROY_WITH_DECAY;
  }

  @Override
  public boolean isEntityDestroyed(EntityRemoveFromWorldEvent ev) {
    // When an entity is removed by chunk unloading, dimension change,
    // or with its player, it is not actually destroyed.
    var reason = ((CraftEntity) ev.getEntity()).getHandle().getRemovalReason();
    return reason != null && reason.shouldDestroy();
  }

  @Override
  public Entity getFakePickupEntity(PlayerPickupItemEvent ev) {
    if (ev instanceof PlayerPickupArrowEvent arrowEvent) return arrowEvent.getArrow();
    return ev.getItem();
  }

  @Override
  public boolean isDuplicateRetract(BlockPistonRetractEvent event) {
    return false;
  }

  @Override
  public boolean doesWaterEvaporate(Block block) {
    // The same positional lookup BucketItem makes before placing water
    return ((CraftWorld) block.getWorld())
        .getHandle()
        .environmentAttributes()
        .getValue(
            EnvironmentAttributes.WATER_EVAPORATES,
            new BlockPos(block.getX(), block.getY(), block.getZ()));
  }

  @Override
  public @Nullable FallingBlock getFallingBlock(EntityChangeBlockEvent event) {
    if (!(event.getEntity() instanceof FallingBlock fallingBlock)) return null;

    Material material = fallingBlock.getBlockData().getMaterial();
    return material == event.getBlock().getType()
            && material != event.getBlockData().getMaterial()
        ? fallingBlock
        : null;
  }
}
