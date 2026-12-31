package tc.oc.pgm.api.event;

import org.bukkit.World;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import tc.oc.pgm.regions.Bounds;

/**
 * Called after blocks in an area were changed in bulk without calling a {@link BlockTransformEvent}
 * for each block, eg: placing or clearing structures.
 */
public class BulkBlockChangeEvent extends Event {
  private static final HandlerList handlers = new HandlerList();

  private final World world;
  private final Bounds bounds;

  public BulkBlockChangeEvent(World world, Bounds bounds) {
    this.world = world;
    this.bounds = bounds;
  }

  /** @return the world the blocks were changed in */
  public World getWorld() {
    return world;
  }

  /** @return the bounds containing all the changed blocks */
  public Bounds getBounds() {
    return bounds;
  }

  @Override
  public HandlerList getHandlers() {
    return handlers;
  }

  public static HandlerList getHandlerList() {
    return handlers;
  }
}
