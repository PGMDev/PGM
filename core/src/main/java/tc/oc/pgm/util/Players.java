package tc.oc.pgm.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;
import tc.oc.pgm.api.Permissions;
import tc.oc.pgm.api.integration.Integration;
import tc.oc.pgm.api.player.MatchPlayer;

public class Players {

  /** Check if both are the same player, even if they have reconnected */
  public static boolean isSelf(CommandSender viewer, Player other) {
    return isSelf(viewer, other.getUniqueId());
  }

  private static boolean isSelf(CommandSender viewer, UUID otherId) {
    return viewer instanceof Player p && p.getUniqueId().equals(otherId);
  }

  public static boolean isVisible(CommandSender viewer, Player other) {
    return isVisible(viewer, other.getUniqueId());
  }

  private static boolean isVisible(CommandSender viewer, UUID otherId) {
    return !Integration.isVanished(otherId) || viewer.hasPermission(Permissions.VANISH);
  }

  public static boolean shouldReveal(CommandSender viewer, Player other) {
    return shouldReveal(viewer, other, Integration.getNick(other));
  }

  /** Like {@link #shouldReveal(CommandSender, Player)}, but for a previously used nick */
  public static boolean shouldReveal(CommandSender viewer, Player other, @Nullable String nick) {
    return isSelf(viewer, other)
        || (isVisible(viewer, other)
            && (nick == null || canRevealNick(viewer, other.getUniqueId())));
  }

  public static @Nullable String getEffectiveNick(CommandSender viewer, Player other) {
    String nick = Integration.getNick(other);
    return nick == null || canRevealNick(viewer, other.getUniqueId()) ? null : nick;
  }

  private static boolean canRevealNick(CommandSender viewer, UUID otherId) {
    return isSelf(viewer, otherId)
        || (viewer instanceof Player p && Integration.isFriend(p.getUniqueId(), otherId))
        || viewer.hasPermission(Permissions.STAFF)
        || Integration.canRevealNick(otherId, viewer);
  }

  public static boolean shouldRevealNick(CommandSender viewer, Player other) {
    return getEffectiveNick(viewer, other) == null;
  }

  public static boolean shouldRevealSkin(CommandSender viewer, UUID otherId) {
    return isSelf(viewer, otherId)
        || (isVisible(viewer, otherId) && canRevealNick(viewer, otherId));
  }

  public static String getVisibleName(CommandSender viewer, Player other) {
    String nick = getEffectiveNick(viewer, other);
    return nick != null ? nick : other.getName();
  }

  public static List<String> getPlayerNames(CommandSender sender, String query) {
    query = query.toLowerCase(Locale.ROOT);
    List<String> matches = new ArrayList<>();
    boolean anyDirect = false;
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (!Players.isVisible(sender, p)) continue;
      String n = Players.getVisibleName(sender, p);
      if (n.toLowerCase(Locale.ROOT).startsWith(query)) {
        if (!anyDirect) {
          anyDirect = true;
          matches.clear();
        }
        matches.add(n);
      } else if (!anyDirect && LiquidMetal.match(n, query)) {
        matches.add(n);
      }
    }
    return matches;
  }

  public static Player getPlayer(CommandSender sender, String query) {
    return StringUtils.bestFuzzyMatch(
        query,
        Bukkit.getOnlinePlayers().stream()
            .filter(p -> Players.isVisible(sender, p))
            .iterator(),
        p -> Players.getVisibleName(sender, p));
  }

  public static MatchPlayer getMatchPlayer(CommandSender sender, String query) {
    return PGM.get().getMatchManager().getPlayer(getPlayer(sender, query));
  }

  public static boolean isFriend(CommandSender viewer, Player other) {
    return viewer instanceof Player && Integration.isFriend((Player) viewer, other);
  }

  public static List<String> suggestPlayers(
      CommandContext<CommandSender> context, CommandInput input) {
    var query = input.lastRemainingToken();
    var suggestions = getPlayerNames(context.sender(), query);
    // Typing "/g Hello Us" suggests "Hello User". Without the prefix, cloud refuses to suggest it.
    var prefix = input.read(input.remainingLength() - query.length());
    suggestions.replaceAll(str -> prefix + str);
    return suggestions;
  }
}
