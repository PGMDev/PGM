package tc.oc.pgm.kits;

import static net.kyori.adventure.text.Component.translatable;
import static tc.oc.pgm.util.bukkit.MiscUtils.MISC_UTILS;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.api.match.MatchScope;
import tc.oc.pgm.api.module.exception.ModuleLoadException;
import tc.oc.pgm.api.player.MatchPlayer;
import tc.oc.pgm.events.ListenerScope;
import tc.oc.pgm.filters.FilterMatchModule;
import tc.oc.pgm.kits.tag.Grenade;
import tc.oc.pgm.kits.tag.ItemTags;
import tc.oc.pgm.util.event.ItemTransferEvent;
import tc.oc.pgm.util.event.PlayerItemTransferEvent;
import tc.oc.pgm.util.inventory.Slot;
import tc.oc.pgm.util.platform.Platform;

@ListenerScope(MatchScope.RUNNING)
public class KitMatchModule implements MatchModule, Listener {

  private final Match match;
  private final Set<KitRule> kitRules;

  public KitMatchModule(Match match, Set<KitRule> kitRules) {
    this.match = match;
    this.kitRules = kitRules;
  }

  @Override
  public void load() throws ModuleLoadException {
    FilterMatchModule fmm = match.needModule(FilterMatchModule.class);

    for (KitRule kitRule : kitRules) {
      switch (kitRule.getAction()) {
        case GIVE:
          fmm.onRise(
              MatchPlayer.class,
              kitRule.getFilter(),
              player -> player.applyKit(kitRule.getKit(), true));
          break;
        case TAKE:
          fmm.onRise(MatchPlayer.class, kitRule.getFilter(), kitRule.getKit()::remove);
          break;
        case LEND:
          fmm.onChange(MatchPlayer.class, kitRule.getFilter(), (player, response) -> {
            if (response) {
              player.applyKit(kitRule.getKit(), true);
            } else {
              kitRule.getKit().remove(player);
            }
          });
          break;
      }
    }
  }

  public boolean isLocked(ItemStack item) {
    return item != null && ItemTags.LOCKED.has(item);
  }

  public boolean isUnshareable(ItemStack item) {
    return item != null && (isLocked(item) || ItemTags.PREVENT_SHARING.has(item));
  }

  public void sendLockWarning(HumanEntity player) {
    MatchPlayer matchPlayer = this.match.getPlayer(player);
    if (matchPlayer != null) {
      matchPlayer.sendWarning(translatable("match.item.locked"));
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onInventoryClick(final InventoryClickEvent event) {
    if (event instanceof InventoryCreativeEvent
        || event.getWhoClicked() != event.getInventory().getHolder()) {
      return;
    }

    // Break out of the switch if the action will move a locked item, otherwise return
    switch (event.getAction()) {
      case HOTBAR_SWAP:
      case HOTBAR_MOVE_AND_READD:
        Slot slot = Slot.Hotbar.forIndex(event.getHotbarButton());
        if (slot == null) return;
        ItemStack item = event.getWhoClicked().getInventory().getItem(slot.getIndex());
        if (isLocked(item)) break;

      case PICKUP_ALL:
      case PICKUP_HALF:
      case PICKUP_SOME:
      case PICKUP_ONE:
      case SWAP_WITH_CURSOR:
      case MOVE_TO_OTHER_INVENTORY:
      case DROP_ONE_SLOT:
      case DROP_ALL_SLOT:
      case COLLECT_TO_CURSOR:
      case NOTHING:
        if (isLocked(event.getCurrentItem())) break;
      default:
        return;
    }

    event.setCancelled(true);
    sendLockWarning(event.getWhoClicked());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onGrenadeLaunch(final ProjectileLaunchEvent event) {
    // Modern has events with the item that was used, see ModernKitMatchModule
    if (Platform.isModern()) return;

    if (event.getEntity().getShooter() instanceof Player player) {
      ItemStack stack = player.getItemInHand();

      // special case for grenade arrows
      if (stack != null && stack.getType() == Material.BOW) {
        int arrows = player.getInventory().first(Material.ARROW);
        if (arrows == -1) return;
        stack = player.getInventory().getItem(arrows);
      }

      setGrenade(stack, event.getEntity());
    }
  }

  public boolean setGrenade(@Nullable ItemStack stack, Entity projectile) {
    if (stack == null) return false;
    Grenade grenade = Grenade.ITEM_TAG.get(stack);
    if (grenade == null) return false;
    grenade.set(PGM.get(), projectile);
    return true;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onGrenadeExplode(final ProjectileHitEvent event) {
    if (event.getEntity().getShooter() instanceof Player) {
      Grenade grenade = Grenade.get(event.getEntity());
      if (grenade != null) {
        MISC_UTILS.createExplosion(event.getEntity(), grenade.power, grenade.fire, grenade.destroy);
        event.getEntity().remove();
      }
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void playerDropItem(PlayerDropItemEvent event) {
    if (isLocked(event.getItemDrop().getItemStack())) {
      event.setCancelled(true);
      sendLockWarning(event.getPlayer());
    } else if (isUnshareable(event.getItemDrop().getItemStack())) {
      event.getItemDrop().remove();
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void processItemRemoval(ItemSpawnEvent event) {
    ItemStack item = event.getEntity().getItemStack();
    if (isUnshareable(item)) {
      event.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void checkItemTransfer(ItemTransferEvent event) {
    checkTransfer(event);
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void checkPlayerItemTransfer(PlayerItemTransferEvent event) {
    checkTransfer(event);
  }

  private void checkTransfer(ItemTransferEvent event) {
    if (event.getReason() == ItemTransferEvent.Reason.PLACE && isUnshareable(event.getItem())) {
      event.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onDeath(PlayerDeathEvent event) {
    event.getDrops().removeIf(this::isUnshareable);
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void checkInfiniteBlocks(BlockPlaceEvent event) {
    final ItemStack item = event.getItemInHand();
    if (ItemTags.INFINITE.has(item)) {
      // Top the stack back up, so placing never depletes it
      item.setAmount(ItemKit.INFINITE_STACK_SIZE);
    }
  }
}
