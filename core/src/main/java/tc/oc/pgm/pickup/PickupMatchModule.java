package tc.oc.pgm.pickup;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.jspecify.annotations.NullMarked;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.api.match.MatchScope;
import tc.oc.pgm.api.match.Tickable;
import tc.oc.pgm.api.player.MatchPlayer;
import tc.oc.pgm.api.time.Tick;
import tc.oc.pgm.events.ListenerScope;

@NullMarked
@ListenerScope(MatchScope.LOADED)
public class PickupMatchModule implements MatchModule, Tickable, Listener {

  private final Match match;
  private final List<Pickup> pickups;

  public PickupMatchModule(Match match, List<Pickup> pickups) {
    this.match = match;
    this.pickups = pickups;
  }

  @Override
  public void tick(Match match, Tick tick) {
    for (Pickup pickup : pickups) {
      pickup.tick(tick);
    }
  }

  @Override
  public void unload() {
    for (Pickup pickup : pickups) {
      pickup.unload();
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onMove(PlayerMoveEvent event) {
    MatchPlayer player = match.getPlayer(event.getPlayer());
    if (player != null) checkPickups(player, event.getFrom(), event.getTo());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onTeleport(PlayerTeleportEvent event) {
    MatchPlayer player = match.getPlayer(event.getPlayer());
    if (player == null || !match.isRunning()) return;

    // Wait until the player has moved and received any spawn kits
    match.getExecutor(MatchScope.RUNNING).execute(() -> {
      if (player.getBukkit().isOnline()) {
        Location location = player.getLocation();
        checkPickups(player, location, location);
      }
    });
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onInteract(PlayerInteractEntityEvent event) {
    if (isPickup(event.getRightClicked())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onInteractAt(PlayerInteractAtEntityEvent event) {
    if (isPickup(event.getRightClicked())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onChunkUnload(ChunkUnloadEvent event) {
    for (Pickup pickup : pickups) {
      pickup.onChunkUnload(event.getChunk());
    }
  }

  private boolean isPickup(Entity entity) {
    for (Pickup pickup : pickups) {
      if (pickup.isEntity(entity)) return true;
    }
    return false;
  }

  private void checkPickups(MatchPlayer player, Location from, Location to) {
    if (!match.isRunning()) return;

    for (Pickup pickup : pickups) {
      if (pickup.canPickup(player, from, to)) {
        pickup.pickup(player);
      }
    }
  }
}
