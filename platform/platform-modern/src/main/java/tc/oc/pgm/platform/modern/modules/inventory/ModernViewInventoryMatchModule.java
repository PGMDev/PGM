package tc.oc.pgm.platform.modern.modules.inventory;

import java.util.Collection;
import java.util.List;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.api.match.MatchScope;
import tc.oc.pgm.api.match.factory.MatchModuleFactory;
import tc.oc.pgm.api.module.exception.ModuleLoadException;
import tc.oc.pgm.events.ListenerScope;
import tc.oc.pgm.inventory.ViewInventoryMatchModule;

@ListenerScope(MatchScope.LOADED)
public class ModernViewInventoryMatchModule implements MatchModule, Listener {

  public static class Factory implements MatchModuleFactory<ModernViewInventoryMatchModule> {
    @Override
    public Collection<Class<? extends MatchModule>> getSoftDependencies() {
      return List.of(ViewInventoryMatchModule.class);
    }

    @Override
    public ModernViewInventoryMatchModule createMatchModule(Match match)
        throws ModuleLoadException {
      return new ModernViewInventoryMatchModule(match);
    }
  }

  private final ViewInventoryMatchModule vimm;

  public ModernViewInventoryMatchModule(Match match) {
    this.vimm = match.needModule(ViewInventoryMatchModule.class);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void updateMonitoredSwap(PlayerSwapHandItemsEvent event) {
    vimm.scheduleCheck(event.getPlayer());
  }
}
