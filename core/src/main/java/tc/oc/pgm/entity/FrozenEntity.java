package tc.oc.pgm.entity;

import static tc.oc.pgm.util.nms.NMSHacks.NMS_HACKS;

import java.util.function.Function;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.metadata.FixedMetadataValue;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;

/**
 * Keeps a single frozen entity in place. The entity is never saved with its chunk, so owners should
 * respawn it once {@link #tick()} reports it as gone.
 */
@NullMarked
public final class FrozenEntity {

  private static final String METADATA_KEY = "FROZEN_ENTITY";

  public enum Status {
    NONE,
    ALIVE,
    UNLOADED,
    REMOVED
  }

  private Status status = Status.NONE;
  private @Nullable Entity entity;
  private @Nullable Location location;

  /**
   * Spawn and freeze an entity at the given location, replacing any existing one.
   *
   * @return the spawned entity, or null if the location's chunk is not loaded
   */
  public @Nullable Entity spawn(Location location, Function<Location, Entity> spawner) {
    if (!isChunkLoaded(location)) return null;

    remove();
    Entity entity = spawner.apply(location);
    try {
      removeJockeys(entity);
      NMS_HACKS.freezeEntity(entity);
    } catch (RuntimeException e) {
      entity.remove();
      throw e;
    }
    entity.setMetadata(METADATA_KEY, new FixedMetadataValue(PGM.get(), true));
    this.entity = entity;
    this.location = location;
    this.status = Status.ALIVE;
    return entity;
  }

  /**
   * Hold the entity in place, or find out why it is gone.
   *
   * @return the current status, which is kept until the entity is spawned again
   */
  public Status tick() {
    Entity entity = this.entity;
    Location location = this.location;
    if (entity == null || location == null) return status;

    if (entity.isValid()) {
      NMS_HACKS.tickFrozenEntity(entity, location);
    } else {
      lose(entity.isDead() || isChunkLoaded(location) ? Status.REMOVED : Status.UNLOADED);
    }
    return status;
  }

  /**
   * Remove the entity if it is in a chunk that is about to unload.
   *
   * @return true if the entity was in the chunk
   */
  public boolean unload(Chunk chunk) {
    Location location = this.location;
    if (location == null
        || !chunk.getWorld().equals(location.getWorld())
        || chunk.getX() != location.getBlockX() >> 4
        || chunk.getZ() != location.getBlockZ() >> 4) {
      return false;
    }
    lose(Status.UNLOADED);
    return true;
  }

  public void remove() {
    lose(Status.NONE);
  }

  private void lose(Status status) {
    if (entity != null) {
      entity.removeMetadata(METADATA_KEY, PGM.get());
      entity.remove();
    }
    this.entity = null;
    this.location = null;
    this.status = status;
  }

  /** Remove any extra mobs that vanilla randomly spawns as a rider or mount of the entity. */
  private static void removeJockeys(Entity entity) {
    Entity rider = entity.getPassenger();
    if (rider != null) {
      entity.eject();
      rider.remove();
    }

    Entity mount = entity.getVehicle();
    if (mount != null) {
      entity.leaveVehicle();
      // Mobs may also mount an entity that was already in the world
      if (mount.getTicksLived() == 0) mount.remove();
    }
  }

  /** Check if an entity is held by any {@link FrozenEntity}. */
  public static boolean isFrozen(Entity entity) {
    return entity.hasMetadata(METADATA_KEY);
  }

  private static boolean isChunkLoaded(Location location) {
    World world = location.getWorld();
    return world != null
        && world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
  }

  public boolean isSpawned() {
    return entity != null;
  }

  public @Nullable Entity getEntity() {
    return entity;
  }

  public boolean is(Entity entity) {
    return entity.equals(this.entity);
  }
}
