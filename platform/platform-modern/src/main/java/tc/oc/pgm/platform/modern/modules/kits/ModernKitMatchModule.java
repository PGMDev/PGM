package tc.oc.pgm.platform.modern.modules.kits;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.papermc.paper.event.player.PlayerSwapWithEquipmentSlotEvent;
import java.util.Collection;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.api.match.MatchScope;
import tc.oc.pgm.api.match.factory.MatchModuleFactory;
import tc.oc.pgm.api.module.exception.ModuleLoadException;
import tc.oc.pgm.events.ListenerScope;
import tc.oc.pgm.kits.KitMatchModule;

@ListenerScope(MatchScope.RUNNING)
public class ModernKitMatchModule implements MatchModule, Listener {

  public static class Factory implements MatchModuleFactory<ModernKitMatchModule> {
    @Override
    public Collection<Class<? extends MatchModule>> getSoftDependencies() {
      return List.of(KitMatchModule.class); // Only load if kit module loads
    }

    @Override
    public ModernKitMatchModule createMatchModule(Match match) throws ModuleLoadException {
      return new ModernKitMatchModule(match);
    }
  }

  private final KitMatchModule kmm;

  public ModernKitMatchModule(Match match) {
    this.kmm = match.needModule(KitMatchModule.class);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onGrenadeLaunch(PlayerLaunchProjectileEvent event) {
    kmm.setGrenade(event.getItemStack(), event.getProjectile());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onGrenadeShoot(EntityShootBowEvent event) {
    if (!(event.getEntity() instanceof Player)) return;
    if (kmm.setGrenade(event.getConsumable(), event.getProjectile())) return;

    // Crossbows can be grenades themselves, while bows only use their ammo
    if (event.getBow() != null && event.getBow().getType() != Material.BOW) {
      kmm.setGrenade(event.getBow(), event.getProjectile());
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onGrenadeCast(PlayerFishEvent event) {
    if (event.getState() == PlayerFishEvent.State.FISHING && event.getHand() != null) {
      kmm.setGrenade(event.getPlayer().getInventory().getItem(event.getHand()), event.getHook());
    }
  }

  @EventHandler(ignoreCancelled = true)
  public void onItemHotbarSwap(PlayerSwapHandItemsEvent event) {
    if (kmm.isLocked(event.getMainHandItem()) || kmm.isLocked(event.getOffHandItem())) {
      event.setCancelled(true);
      kmm.sendLockWarning(event.getPlayer());
    }
  }

  @EventHandler(ignoreCancelled = true)
  public void onItemArmorSwap(PlayerSwapWithEquipmentSlotEvent event) {
    if (kmm.isLocked(event.getItemInHand()) || kmm.isLocked(event.getItemToSwap())) {
      event.setCancelled(true);
      kmm.sendLockWarning(event.getPlayer());
    }
  }
}
