package tc.oc.pgm.util.player;

import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.Component.virtual;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.VirtualComponentRenderer;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.UnknownNullability;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;
import tc.oc.pgm.api.party.Party;
import tc.oc.pgm.api.player.MatchPlayer;
import tc.oc.pgm.api.player.MatchPlayerState;
import tc.oc.pgm.util.named.NameStyle;

/** PlayerComponent is used to format player names in a consistent manner with optional styling */
public final class PlayerComponent implements VirtualComponentRenderer<CommandSender> {

  public static final Component UNKNOWN =
      translatable("misc.unknown", PlayerRenderer.OFFLINE_COLOR, TextDecoration.ITALIC);
  public static final Component CONSOLE =
      translatable("misc.console", PlayerRenderer.OFFLINE_COLOR, TextDecoration.ITALIC);

  public static final PlayerRenderer RENDERER = new PlayerRenderer();

  // The data for player being rendered.
  private final @Nullable Player player;
  private final @NonNull PlayerData data;

  private PlayerComponent(@Nullable Player player, @NonNull PlayerData data) {
    this.player = player;
    this.data = data;
  }

  public static Component player(@Nullable UUID playerId, @NonNull NameStyle style) {
    MatchPlayer player = PGM.get().getMatchManager().getPlayer(playerId);
    if (player != null) return player(player, style);

    // Fallback to resolving the user
    return PGM.get().getDatastore().getUsername(playerId).getName(style);
  }

  public static Component player(CommandSender sender) {
    return player(sender, NameStyle.FANCY);
  }

  public static Component player(CommandSender sender, @NonNull NameStyle style) {
    if (sender == null) return UNKNOWN;
    if (sender instanceof Player p) return player(p, style);
    return CONSOLE;
  }

  public static Component player(Player player, @NonNull NameStyle style) {
    if (player == null) return UNKNOWN;
    return build(player, new PlayerData(player, style));
  }

  public static Component player(
      @Nullable Player player, @Nullable String username, @NonNull NameStyle style) {
    if (player == null && username == null) return UNKNOWN;
    return build(player, new PlayerData(player, username, style));
  }

  public static Component player(@Nullable MatchPlayerState player, @NonNull NameStyle style) {
    if (player == null) return UNKNOWN;
    return build(Bukkit.getPlayer(player.getId()), new PlayerData(player, style));
  }

  public static Component player(@Nullable MatchPlayer player, @NonNull NameStyle style) {
    if (player == null) return UNKNOWN;
    return player(player, player.getParty(), style);
  }

  /** Get a player's name colored for the given party, instead of their current one */
  public static Component player(
      @NonNull MatchPlayer player, @Nullable Party party, @NonNull NameStyle style) {
    return build(player.getBukkit(), new PlayerData(player, party, style));
  }

  private static Component build(@Nullable Player player, @NonNull PlayerData data) {
    return virtual(CommandSender.class, new PlayerComponent(player, data));
  }

  @Override
  public @UnknownNullability ComponentLike apply(@NonNull CommandSender viewer) {
    // Render using a specialized render, which caches results
    return RENDERER.render(data, new PlayerRelationship(player, data.nick, viewer));
  }

  @Override
  public @NonNull String fallbackString() {
    return "Unknown";
  }
}
