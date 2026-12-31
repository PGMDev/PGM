package tc.oc.pgm.util.player;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.integration.Integration;
import tc.oc.pgm.util.Players;

record PlayerRelationship(boolean reveal, boolean self, boolean friend, boolean squad) {
  public PlayerRelationship(
      @Nullable UUID uuid, @Nullable String nick, @NonNull CommandSender viewer) {
    this(
        uuid != null && Players.shouldReveal(viewer, uuid, nick),
        uuid != null && Players.isSelf(viewer, uuid),
        uuid != null && Players.isFriend(viewer, uuid),
        uuid != null && areInSquad(viewer, Bukkit.getPlayer(uuid)));
  }

  private static boolean areInSquad(CommandSender viewer, @Nullable Player other) {
    return other != null && viewer instanceof Player p && Integration.areInSquad(p, other);
  }
}
