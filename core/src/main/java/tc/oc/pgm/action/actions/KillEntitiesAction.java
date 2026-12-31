package tc.oc.pgm.action.actions;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import tc.oc.pgm.action.ActionContext;
import tc.oc.pgm.api.filter.Filter;
import tc.oc.pgm.api.filter.query.Query;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.player.MatchPlayer;
import tc.oc.pgm.entity.FrozenEntity;
import tc.oc.pgm.filters.query.EntityQuery;
import tc.oc.pgm.payload.Payload;
import tc.oc.pgm.shops.ShopMatchModule;
import tc.oc.pgm.tracker.TrackerMatchModule;

public class KillEntitiesAction extends AbstractAction<Match> {

  private final Filter filter;
  private final boolean players;

  public KillEntitiesAction(Filter filter, boolean players) {
    super(Match.class);
    this.filter = filter;
    this.players = players;
  }

  @Override
  public void trigger(Match match, ActionContext context) {
    ShopMatchModule shops = match.getModule(ShopMatchModule.class);
    for (Entity entity : match.getWorld().getEntities()) {
      if (entity instanceof Player) {
        MatchPlayer player = players ? match.getParticipant(entity) : null;
        if (player != null && matches(player, context)) {
          match.needModule(TrackerMatchModule.class).getDeathTracker().kill(player);
        }
        continue;
      }

      if (Payload.isPayload(entity)) continue;
      if (!matches(new EntityQuery(entity), context)) continue;

      if (!FrozenEntity.isFrozen(entity)) {
        entity.remove();
      } else if (shops != null) {
        // Other frozen entities are exempt
        shops.removeKeeper(entity);
      }
    }
  }

  private boolean matches(Query query, ActionContext context) {
    return filter.query(query, context.frame()) == Filter.QueryResponse.ALLOW;
  }
}
