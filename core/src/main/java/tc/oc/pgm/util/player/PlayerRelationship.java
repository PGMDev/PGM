package tc.oc.pgm.util.player;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.integration.Integration;
import tc.oc.pgm.util.Players;

record PlayerRelationship(boolean reveal, boolean self, boolean friend, boolean squad) {
  public PlayerRelationship(
      @Nullable Player pl, @Nullable String nick, @NonNull CommandSender viewer) {
    this(
        pl != null && Players.shouldReveal(viewer, pl, nick),
        pl != null && Players.isSelf(viewer, pl),
        pl != null && Players.isFriend(viewer, pl),
        pl != null && viewer instanceof Player && Integration.areInSquad((Player) viewer, pl));
  }
}
