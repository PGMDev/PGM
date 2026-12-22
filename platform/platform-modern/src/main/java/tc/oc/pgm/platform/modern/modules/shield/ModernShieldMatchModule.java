package tc.oc.pgm.platform.modern.modules.shield;

import static tc.oc.pgm.util.nms.PlayerUtils.PLAYER_UTILS;

import io.papermc.paper.event.entity.EntityEffectTickEvent;
import java.util.Collection;
import java.util.List;
import net.minecraft.world.effect.MobEffects;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.api.match.MatchScope;
import tc.oc.pgm.api.match.factory.MatchModuleFactory;
import tc.oc.pgm.api.module.exception.ModuleLoadException;
import tc.oc.pgm.events.ListenerScope;
import tc.oc.pgm.kits.KitMatchModule;
import tc.oc.pgm.shield.ShieldMatchModule;

/** Makes absorption effects work with shields like they do in legacy. */
@ListenerScope(MatchScope.LOADED)
public class ModernShieldMatchModule implements MatchModule, Listener {

  public static class Factory implements MatchModuleFactory<ModernShieldMatchModule> {
    @Override
    public Collection<Class<? extends MatchModule>> getSoftDependencies() {
      return List.of(ShieldMatchModule.class, KitMatchModule.class);
    }

    @Override
    public ModernShieldMatchModule createMatchModule(Match match) throws ModuleLoadException {
      return new ModernShieldMatchModule(match);
    }
  }

  private final ShieldMatchModule shields;
  private final boolean hasShieldKits;

  public ModernShieldMatchModule(Match match) {
    this.shields = match.needModule(ShieldMatchModule.class);
    this.hasShieldKits = match.needModule(KitMatchModule.class).hasShields();
  }

  @EventHandler(ignoreCancelled = true)
  public void onEffectTick(EntityEffectTickEvent event) {
    if (!hasShieldKits || !event.getType().equals(PotionEffectType.ABSORPTION)) return;
    if (!(event.getEntity() instanceof Player player)) return;

    // All the tick does is end the effect early if there's no absorption left. Must be prevented
    // even without a shield, as the player may get one while the effect should still be active.
    event.setCancelled(true);

    // Stronger effects replace weaker ones, instead of letting them resume afterwards
    if (shields.hasShield(player)) {
      var effect = ((CraftPlayer) player).getHandle().getEffect(MobEffects.ABSORPTION);
      if (effect != null) effect.hiddenEffect = null;
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onEffectChange(EntityPotionEffectEvent event) {
    PotionEffect oldEffect = event.getOldEffect();
    PotionEffect newEffect = event.getNewEffect();
    if (oldEffect == null || newEffect == null) return;
    if (!newEffect.getType().equals(PotionEffectType.ABSORPTION)) return;
    if (newEffect.getAmplifier() >= oldEffect.getAmplifier()) return;
    if (!(event.getEntity() instanceof Player player) || !shields.hasShield(player)) return;

    // Weaker effects refill the active one, instead of taking over once it ends
    event.setCancelled(true);
    double refilled = 4 * (1 + oldEffect.getAmplifier());
    PLAYER_UTILS.setAbsorption(player, Math.max(PLAYER_UTILS.getAbsorption(player), refilled));
  }
}
