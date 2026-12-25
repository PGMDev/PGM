package tc.oc.pgm.api.integration;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.util.skin.Skin;

/**
 * Provides player nicknames and disguises.
 *
 * <p>Integrations must call a {@link tc.oc.pgm.api.event.NameDecorationChangeEvent} when a player's
 * nickname, disguise skin, or who can see through them changes. They must also disguise the player
 * in-game themselves, but not by changing their profile, since PGM reads the real skin from it.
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
   * Get a nicknamed player's disguise skin
   *
   * @param player The nicknamed player
   * @return Their disguise skin, or null for the player's original skin
   */
  @Nullable
  default Skin getDisguiseSkin(Player player) {
    return null;
  }

  /**
   * Get whether to let a viewer see through a player's disguise, besides friends and staff who
   * always can. Use {@link tc.oc.pgm.util.Players#shouldRevealDisguise} to check for all of them.
   *
   * @param player The disguised player
   * @param viewer The viewer
   * @return True to also show the viewer the player's real name and skin
   */
  default boolean canRevealDisguise(Player player, CommandSender viewer) {
    return false;
  }
}
