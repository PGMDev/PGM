package tc.oc.pgm.entity;

import static tc.oc.pgm.entity.FrozenEntity.isFrozen;
import static tc.oc.pgm.util.nms.NMSHacks.NMS_HACKS;

import com.destroystokyo.paper.event.entity.EntityZapEvent;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import tc.oc.pgm.util.event.entity.PotionEffectAddEvent;

/** Prevents any {@link FrozenEntity} from being altered by, or affecting, the world around it. */
public class FrozenEntityListener implements Listener {

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onDamage(EntityDamageEvent event) {
    if (isFrozen(event.getEntity())
        || (event instanceof EntityDamageByEntityEvent byEntity
            && isFrozen(byEntity.getDamager()))) {
      event.setCancelled(true);
    }
  }

  @EventHandler(ignoreCancelled = true)
  public void onDeath(EntityDeathEvent event) {
    if (!isFrozen(event.getEntity())) return;
    event.setDroppedExp(0);
    event.getDrops().clear();
  }

  @EventHandler(ignoreCancelled = true)
  public void onTeleport(EntityTeleportEvent event) {
    Entity entity = event.getEntity();
    if (!isFrozen(entity)) return;
    event.setCancelled(true);

    // On 1.8 endermen have already moved, and cancelling does not move them back
    Location from = event.getFrom();
    Location current = entity.getLocation();
    from.setYaw(current.getYaw());
    from.setPitch(current.getPitch());
    NMS_HACKS.tickFrozenEntity(entity, from);
  }

  @EventHandler(ignoreCancelled = true)
  public void onZap(EntityZapEvent event) {
    if (isFrozen(event.getEntity())) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onCombust(EntityCombustEvent event) {
    if (isFrozen(event.getEntity())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  public void onIgnite(BlockIgniteEvent event) {
    Entity igniter = event.getIgnitingEntity();
    if (igniter != null && isFrozen(igniter)) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onExplosionPrime(ExplosionPrimeEvent event) {
    if (isFrozen(event.getEntity())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  public void onBlockForm(EntityBlockFormEvent event) {
    if (isFrozen(event.getEntity())) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onPotionEffectAdd(PotionEffectAddEvent event) {
    if (isFrozen(event.getEntity())) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onHangingBreak(HangingBreakEvent event) {
    if (isFrozen(event.getEntity())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
    if (isFrozen(event.getRightClicked())) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onVehicleDamage(VehicleDamageEvent event) {
    if (isFrozen(event.getVehicle())) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onVehicleDestroy(VehicleDestroyEvent event) {
    if (isFrozen(event.getVehicle())) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onVehicleEnter(VehicleEnterEvent event) {
    if (isFrozen(event.getVehicle()) || isFrozen(event.getEntered())) event.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  public void onVehicleCollide(VehicleEntityCollisionEvent event) {
    if (isFrozen(event.getVehicle())) event.setCancelled(true);
  }
}
