package tc.oc.pgm.api.integration;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** FriendIntegration - Determine whether two players are friends * */
public interface FriendIntegration {

  /**
   * Get whether the two players are friends
   *
   * @param a - The first player
   * @param b - The second player
   * @return true if friends, false if not
   */
  boolean isFriend(Player a, Player b);

  /**
   * Get whether the two players are friends. Integrations should override this to support offline
   * players, as they are never friends by default.
   *
   * @param a - The first player's id
   * @param b - The second player's id
   * @return true if friends, false if not
   */
  default boolean isFriend(UUID a, UUID b) {
    Player playerA = Bukkit.getPlayer(a);
    Player playerB = Bukkit.getPlayer(b);
    return playerA != null && playerB != null && isFriend(playerA, playerB);
  }
}
