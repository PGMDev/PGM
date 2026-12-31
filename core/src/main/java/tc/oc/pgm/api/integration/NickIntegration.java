package tc.oc.pgm.api.integration;

import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.util.skin.Skin;

/**
 * Provides player nicknames and fake skins.
 *
 * <p>Integrations must call a {@link tc.oc.pgm.api.event.NameDecorationChangeEvent} when a player's
 * nickname, fake skin, or who can see through them changes. They must also apply both in-game, but
 * without changing the player's profile, since PGM reads the real skin from it.
 */
public interface NickIntegration {

  /**
   * Get a player's nickname
   *
   * @param player The player
   * @return Their nickname, or null if they are not nicked
   */
  @Nullable
  String getNick(Player player);

  /**
   * Get a player's fake skin
   *
   * @param player The player
   * @return Their fake skin, or null for the player's original skin
   */
  @Nullable
  default Skin getFakeSkin(Player player) {
    return null;
  }

  /**
   * Check if a viewer can see through a player's nickname and fake skin. The player themselves,
   * friends and staff always can, so this is only for additional viewers. Use
   * {@link tc.oc.pgm.util.Players#shouldRevealNick} or
   * {@link tc.oc.pgm.util.Players#shouldRevealSkin} to check for all.
   *
   * @param playerId The id of the player, who may no longer be nicked or online
   * @param viewer The viewer
   * @return True if the viewer can see the player's real name and skin
   */
  default boolean canRevealNick(UUID playerId, CommandSender viewer) {
    return false;
  }
}
