package tc.oc.pgm.platform.sportpaper.impl;

import static net.kyori.adventure.key.Key.key;
import static tc.oc.pgm.util.platform.Supports.Priority.HIGH;
import static tc.oc.pgm.util.platform.Supports.Variant.SPORTPAPER;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.minecraft.server.v1_8_R3.EntityPotion;
import net.minecraft.server.v1_8_R3.NBTCompressedStreamTools;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_8_R3.CraftSound;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack;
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
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.platform.sportpaper.material.LegacyMaterialData;
import tc.oc.pgm.util.DataVersions;
import tc.oc.pgm.util.bukkit.MiscUtils;
import tc.oc.pgm.util.material.BlockMaterialData;
import tc.oc.pgm.util.material.Materials;
import tc.oc.pgm.util.platform.Supports;

@Supports(value = SPORTPAPER, priority = HIGH)
public class SpMiscUtil implements MiscUtils {
  private static final byte NBT_TAG_ANY_NUMERIC = 99;

  @Override
  public boolean yield(Event event) {
    event.yield();
    return true;
  }

  @Override
  public EventException createEventException(Throwable cause, Event event) {
    return new EventException(cause, event);
  }

  @Override
  public void createExplosion(Entity source, float power, boolean fire, boolean destroy) {
    source.getWorld().createExplosion(source, source.getLocation(), power, fire, destroy);
  }

  @Override
  public PlayerDeathEvent createDeathEvent(
      Player player, EntityDamageEvent.DamageCause dmg, List<ItemStack> drops, String msg) {
    return new PlayerDeathEvent(player, drops, 0, msg);
  }

  @Override
  public EntityChangeBlockEvent createEntityChangeBlockEvent(
      Player player, Block block, BlockMaterialData md) {
    return new EntityChangeBlockEvent(
        player, block, md.getItemType(), ((LegacyMaterialData) md).getData());
  }

  @Override
  public int getDurationTicks(EntityCombustEvent event) {
    return event.getDuration();
  }

  @Override
  public ThrownPotion spawnPotion(Location loc, ItemStack item) {
    net.minecraft.server.v1_8_R3.World world = ((CraftWorld) loc.getWorld()).getHandle();
    EntityPotion potion =
        new EntityPotion(world, loc.getX(), loc.getY(), loc.getZ(), CraftItemStack.asNMSCopy(item));
    world.addEntity(potion);
    return (ThrownPotion) potion.getBukkitEntity();
  }

  @Override
  public double getArrowDamage(Arrow arrow) {
    return arrow.spigot().getDamage();
  }

  @Override
  public int getWorldDataVersion(Path levelDat) {
    try {
      var dataTag = NBTCompressedStreamTools.a(Files.newInputStream(levelDat)).getCompound("Data");
      return dataTag.hasKeyOfType("DataVersion", NBT_TAG_ANY_NUMERIC)
          ? dataTag.getInt("DataVersion")
          : DataVersions.LEGACY;
    } catch (Throwable ignored) {
      // In case we cannot read the level.dat file, return a constant
      return DataVersions.LEGACY;
    }
  }

  @Override
  public List<File> getWorldDirectories() {
    return List.of(Bukkit.getWorldContainer());
  }

  @Override
  @SuppressWarnings("PatternValidation")
  public Key getSoundKey(String name) {
    return key(CraftSound.getSound(Sound.valueOf(name)));
  }

  @Override
  public boolean isPowerEnchanted(Projectile proj) {
    // Arrows with damage > 2 are from power bows.
    return proj instanceof Arrow arrow && arrow.spigot().getDamage() > 2.0D;
  }

  @Override
  public boolean isDestructiveExplosion(Event ev) {
    // 1.8 has no non-destructive explosions, so any explosion event is destructive
    return ev instanceof BlockExplodeEvent || ev instanceof EntityExplodeEvent;
  }

  @Override
  public boolean isEntityDestroyed(EntityRemoveFromWorldEvent ev) {
    // When an entity is removed by chunk unloading, it's not destroyed
    return ev.getEntity().isDead();
  }

  @Override
  public Entity getFakePickupEntity(PlayerPickupItemEvent ev) {
    return ev.getItem();
  }

  @Override
  public boolean isDuplicateRetract(BlockPistonRetractEvent event) {
    // Pistons on legacy fire retract events twice, unless they are sticky pistons, and
    // BlockPistonEvent's isSticky check reports all moving pistons as sticky, so we check the block
    // data here
    Block piston = event.getBlock();
    return piston.getType() == Materials.MOVING_PISTON && (piston.getData() & 0x8) == 0;
  }

  @Override
  public boolean doesWaterEvaporate(Block block) {
    // The flag ItemBucket reads before placing water, set by the nether's world provider
    return ((CraftWorld) block.getWorld()).getHandle().worldProvider.n();
  }

  @Override
  public @Nullable FallingBlock getFallingBlock(EntityChangeBlockEvent event) {
    if (!(event.getEntity() instanceof FallingBlock fallingBlock)) return null;

    Material material = fallingBlock.getMaterial();
    return material == event.getBlock().getType() && material != event.getTo()
        ? fallingBlock
        : null;
  }
}
