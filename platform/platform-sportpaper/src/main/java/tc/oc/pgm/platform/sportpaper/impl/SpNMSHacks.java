package tc.oc.pgm.platform.sportpaper.impl;

import static tc.oc.pgm.util.nms.Packets.ENTITIES;
import static tc.oc.pgm.util.platform.Supports.Variant.SPORTPAPER;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.server.v1_8_R3.ChunkSection;
import net.minecraft.server.v1_8_R3.EntityArrow;
import net.minecraft.server.v1_8_R3.EntityChicken;
import net.minecraft.server.v1_8_R3.EntityFireball;
import net.minecraft.server.v1_8_R3.EntityFireworks;
import net.minecraft.server.v1_8_R3.EntityInsentient;
import net.minecraft.server.v1_8_R3.EntityTypes;
import net.minecraft.server.v1_8_R3.IBlockData;
import net.minecraft.server.v1_8_R3.IDataManager;
import net.minecraft.server.v1_8_R3.NBTTagCompound;
import net.minecraft.server.v1_8_R3.ServerNBTManager;
import net.minecraft.server.v1_8_R3.WorldData;
import net.minecraft.server.v1_8_R3.WorldServer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_8_R3.CraftChunk;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftFireball;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftFirework;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftItem;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_8_R3.util.CraftMagicNumbers;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.util.chunk.NullChunkGenerator;
import tc.oc.pgm.util.material.BlockMaterialData;
import tc.oc.pgm.util.nms.NMSHacks;
import tc.oc.pgm.util.platform.Supports;
import tc.oc.pgm.util.reflect.ReflectionUtils;
import tc.oc.pgm.util.skin.Skin;

@Supports(SPORTPAPER)
public class SpNMSHacks implements NMSHacks {
  @Override
  public void skipFireworksLaunch(Firework firework) {
    EntityFireworks entityFirework = ((CraftFirework) firework).getHandle();
    entityFirework.expectedLifespan = 2;
    entityFirework.ticksFlown = 2;
    ENTITIES
        .entityMetadataPacket(firework.getEntityId(), firework, false)
        .sendToViewers(firework, false);
  }

  @Override
  public boolean isCraftItemArrowEntity(PlayerPickupItemEvent event) {
    return ((CraftItem) event.getItem()).getHandle() instanceof EntityArrow;
  }

  @Override
  public @Nullable Function<Location, Entity> copyEntity(Entity entity) {
    NBTTagCompound saved = new NBTTagCompound();
    if (!((CraftEntity) entity).getHandle().c(saved)) return null;
    saved.remove("UUIDMost");
    saved.remove("UUIDLeast");

    return location -> {
      WorldServer world = ((CraftWorld) location.getWorld()).getHandle();
      var copy = EntityTypes.a((NBTTagCompound) saved.clone(), world);
      copy.setPositionRotation(
          location.getX(),
          location.getY(),
          location.getZ(),
          location.getYaw(),
          location.getPitch());
      world.addEntity(copy, SpawnReason.CUSTOM);
      return copy.getBukkitEntity();
    };
  }

  @Override
  public void freezeEntity(Entity entity) {
    if (entity instanceof LivingEntity living) {
      living.setRemoveWhenFarAway(false);
      living.setCanPickupItems(false);
    }
    if (entity instanceof ArmorStand stand) stand.setGravity(false);
    if (entity instanceof TNTPrimed tnt) tnt.setFuseTicks(Integer.MAX_VALUE);

    // setNoAi
    var handle = ((CraftEntity) entity).getHandle();
    if (handle instanceof EntityInsentient insentient) insentient.k(true);

    // setEggLayTime
    if (handle instanceof EntityChicken chicken) chicken.bs = Integer.MAX_VALUE;

    // Set head and body yaw
    handle.f(handle.yaw);
    handle.g(handle.yaw);
  }

  @Override
  public void tickFrozenEntity(Entity entity, Location location) {
    var handle = ((CraftEntity) entity).getHandle();
    handle.motX = handle.motY = handle.motZ = 0;
    handle.velocityChanged = false;
    handle.fallDistance = 0;
    handle.setPositionRotation(
        location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
  }

  @Override
  public void setupPickup(Entity entity) {
    // Unlike modern, 1.8 has no API to hide an ender crystal's bedrock base
  }

  @Override
  public Vector getBoundingBoxCenter(Entity entity) {
    var nmsEntity = ((CraftEntity) entity).getHandle();
    var box = nmsEntity.getBoundingBox();
    return new Vector((box.a + box.d) / 2d, (box.b + box.e) / 2d, (box.c + box.f) / 2d);
  }

  @Override
  public Vector getBoundingBoxSize(Entity entity) {
    var box = ((CraftEntity) entity).getHandle().getBoundingBox();
    return new Vector(box.d - box.a, box.e - box.b, box.f - box.c);
  }

  @Override
  public void setFireballDirection(Fireball entity, Vector direction) {
    EntityFireball fireball = ((CraftFireball) entity).getHandle();
    fireball.dirX = direction.getX() * 0.1D;
    fireball.dirY = direction.getY() * 0.1D;
    fireball.dirZ = direction.getZ() * 0.1D;
  }

  @Override
  public long getMonotonicTime(World world) {
    return ((CraftWorld) world).getHandle().getTime();
  }

  @Override
  public void resumeServer() {
    if (Bukkit.getServer().isSuspended()) Bukkit.getServer().setSuspended(false);
  }

  @Override
  public Inventory createFakeInventory(Player viewer, Inventory realInventory) {
    if (realInventory.hasCustomName()) {
      //noinspection deprecation
      return realInventory instanceof DoubleChestInventory
          ? Bukkit.createInventory(viewer, realInventory.getSize(), realInventory.getName())
          : Bukkit.createInventory(viewer, realInventory.getType(), realInventory.getName());
    } else {
      return realInventory instanceof DoubleChestInventory
          ? Bukkit.createInventory(viewer, realInventory.getSize())
          : Bukkit.createInventory(viewer, realInventory.getType());
    }
  }

  @Override
  public List<Block> getBlocks(Chunk bukkitChunk, Material material) {
    CraftChunk craftChunk = (CraftChunk) bukkitChunk;
    List<Block> blocks = new ArrayList<>();

    net.minecraft.server.v1_8_R3.Block nmsBlock = CraftMagicNumbers.getBlock(material);
    net.minecraft.server.v1_8_R3.Chunk chunk = craftChunk.getHandle();

    for (ChunkSection section : chunk.getSections()) {
      if (section == null || section.a()) continue; // ChunkSection.a() -> true if section is empty

      char[] blockIds = section.getIdArray();
      for (int i = 0; i < blockIds.length; i++) {
        // This does a lookup in the block registry, but does not create any objects, so should be
        // pretty efficient
        IBlockData blockData = net.minecraft.server.v1_8_R3.Block.d.a(blockIds[i]);
        if (blockData != null && blockData.getBlock() == nmsBlock) {
          blocks.add(
              bukkitChunk.getBlock(i & 0xf, section.getYPosition() | (i >> 8), (i >> 4) & 0xf));
        }
      }
    }

    return blocks;
  }

  @Override
  public void setSkullMetaOwner(SkullMeta meta, String name, UUID uuid, Skin skin) {
    meta.setOwner(name, uuid, new org.bukkit.Skin(skin.getData(), skin.getSignature()));
  }

  @Override
  public World createWorld(String worldName, World.Environment env, boolean terrain, long seed) {
    WorldCreator creator = new WorldCreator(worldName);

    IDataManager sdm =
        new ServerNBTManager(Bukkit.getServer().getWorldContainer(), worldName, true);
    WorldData worldData = sdm.getWorldData();
    if (worldData != null) {
      creator
          .generateStructures(worldData.shouldGenerateMapFeatures())
          .generatorSettings(worldData.getGeneratorOptions())
          .seed(worldData.getSeed())
          .type(org.bukkit.WorldType.getByName(worldData.getType().name()));
    }

    return Bukkit.getServer()
        .createWorld(creator
            .environment(env)
            .generator(terrain ? null : NullChunkGenerator.INSTANCE)
            .seed(terrain ? seed : creator.seed()));
  }

  @Override
  public boolean canMineBlock(BlockMaterialData blockMaterial, Player player) {
    ItemStack tool = player.getItemInHand();

    net.minecraft.server.v1_8_R3.Block nmsBlock =
        CraftMagicNumbers.getBlock(blockMaterial.getItemType());
    net.minecraft.server.v1_8_R3.Item nmsTool =
        tool == null ? null : CraftMagicNumbers.getItem(tool.getType());

    return nmsBlock != null
        && (nmsBlock.getMaterial().isAlwaysDestroyable()
            || (nmsTool != null && nmsTool.canDestroySpecialBlock(nmsBlock)));
  }

  @Override
  public void resetDimension(World world) {
    var nmsWorld = ((CraftWorld) world).getHandle();
    try {
      nmsWorld.dimension = 11;
    } catch (IllegalAccessError e) {

      Field worldServerField = ReflectionUtils.getField(CraftWorld.class, "world");
      Field dimensionField = ReflectionUtils.getField(WorldServer.class, "dimension");
      Field modifiersField = ReflectionUtils.getField(Field.class, "modifiers");

      try {
        modifiersField.setInt(dimensionField, dimensionField.getModifiers() & ~Modifier.FINAL);
        dimensionField.set(worldServerField.get(world), 11);
      } catch (IllegalAccessException ex) {
        // No-op, newer version of Java have disabled modifying final fields
      }
    }
  }

  @Override
  public void cleanupWorld(World world) {
    var nmsWorld = ((CraftWorld) world).getHandle();
    nmsWorld.craftingManager.lastCraftView = null;
    world.setKeepSpawnInMemory(false);
  }

  @Override
  public void cleanupPlayer(Player player) {
    var nmsPlayer = ((CraftPlayer) player).getHandle();
    nmsPlayer.killer = null;
    nmsPlayer.p(null); // Resets who last hit the entityLiving
  }

  @Override
  public double getTPS() {
    return Bukkit.getServer().spigot().getTPS()[0];
  }

  @Override
  public void postToMainThread(Plugin plugin, boolean priority, Runnable task) {
    Bukkit.getServer().postToMainThread(plugin, priority, task);
  }

  @Override
  public int getMaxWorldSize(World world) {
    return ((CraftWorld) world).getHandle().getWorldBorder().l();
  }

  @Override
  public int allocateEntityId() {
    return Bukkit.allocateEntityId();
  }

  @Override
  public boolean isLegacyWorld(World world) {
    return true;
  }
}
