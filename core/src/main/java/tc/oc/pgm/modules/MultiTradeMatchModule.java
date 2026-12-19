package tc.oc.pgm.modules;

import static tc.oc.pgm.util.inventory.InventoryUtils.INVENTORY_UTILS;

import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Villager;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;
import tc.oc.pgm.api.filter.Filter;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.api.match.MatchScope;
import tc.oc.pgm.events.ListenerScope;
import tc.oc.pgm.filters.query.EntityQuery;

@ListenerScope(MatchScope.LOADED)
public class MultiTradeMatchModule implements MatchModule, Listener {

  private final Logger logger;
  private final Filter filter;
  private boolean ok = true;

  public MultiTradeMatchModule(Match match, Filter filter) {
    this.logger = PGM.get().getGameLogger();
    this.filter = filter;
  }

  private boolean isMultiTrade(@Nullable Event event, Villager villager) {
    return filter.query(new EntityQuery(event, villager)).isAllowed();
  }

  @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
  public void onInteract(PlayerInteractEntityEvent event) {
    if (event.getRightClicked() instanceof Villager villager) {
      // Fallback to vanilla trading if multi trade does not work or is disabled for this villager
      if (!ok || !isMultiTrade(event, villager)) return;

      event.setCancelled(true);
      try {
        if (INVENTORY_UTILS.openVillagerCopy(villager, event.getPlayer())) return;

        logger.log(Level.WARNING, "<multitrade/> is not compatible with your server version");
        ok = false;
      } catch (Throwable t) {
        logger.log(
            Level.WARNING,
            String.format(
                "Villager at (%s) has invalid NBT data",
                event.getRightClicked().getLocation().toVector()),
            t);
        ok = false;
      }
    }
  }
}
