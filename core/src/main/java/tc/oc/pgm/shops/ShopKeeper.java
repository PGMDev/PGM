package tc.oc.pgm.shops;

import static tc.oc.pgm.util.bukkit.BukkitUtils.colorize;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.points.PointProvider;

public class ShopKeeper {

  private final String name;
  private final PointProvider location;
  private final Class<? extends Entity> type;
  private final Shop shop;

  public ShopKeeper(
      @Nullable String name, PointProvider location, Class<? extends Entity> type, Shop shop) {
    this.name = name;
    this.location = location;
    this.type = type;
    this.shop = shop;
  }

  public Shop getShop() {
    return shop;
  }

  public Class<? extends Entity> getType() {
    return type;
  }

  public String getName() {
    return name == null || name.isEmpty() ? ChatColor.GRAY + getShop().getId() : colorize(name);
  }

  public Location getLocation(Match match) {
    if (match == null) throw new IllegalArgumentException("Match can not be null!");
    return location.getPoint(match, null);
  }

  public Entity spawn(Location loc) {
    Entity keeper = loc.getWorld().spawn(loc, type);
    keeper.setCustomName(getName());
    keeper.setCustomNameVisible(true);
    return keeper;
  }
}
