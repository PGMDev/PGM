package tc.oc.pgm.shield;

import static tc.oc.pgm.util.nms.PlayerUtils.PLAYER_UTILS;

import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.Tickable;
import tc.oc.pgm.api.player.MatchPlayer;
import tc.oc.pgm.api.time.Tick;
import tc.oc.pgm.util.ClassLogger;
import tc.oc.pgm.util.TimeUtils;
import tc.oc.pgm.util.bukkit.PotionEffects;
import tc.oc.pgm.util.bukkit.Sounds;
import tc.oc.pgm.util.event.entity.PotionEffectAddEvent;
import tc.oc.pgm.util.event.entity.PotionEffectRemoveEvent;

public class ShieldPlayerModule implements Tickable {

  private final Logger logger;
  private final MatchPlayer player;
  private final Player bukkit;
  private final ShieldParameters parameters;

  // Current shield strength, which may be less than the player's absorption
  // if they are getting some from a potion effect.
  private double shieldHealth;

  // Ticks until next shield recharge.
  private long rechargeTicks;

  public ShieldPlayerModule(Logger logger, MatchPlayer player, ShieldParameters parameters) {
    this.logger = ClassLogger.get(logger, getClass(), player.getBukkit().getName());
    this.player = player;
    this.bukkit = player.getBukkit();
    this.parameters = parameters;
    this.shieldHealth = parameters.maxHealth;
  }

  double getAbsorption() {
    return PLAYER_UTILS.getAbsorption(bukkit);
  }

  void setAbsorption(double absorption) {
    PLAYER_UTILS.setAbsorption(bukkit, absorption);
  }

  void addAbsorption(double delta) {
    if (delta != 0d) setAbsorption(getAbsorption() + delta);
  }

  public void apply() {
    PLAYER_UTILS.setAbsorptionCap(bukkit, parameters.maxHealth);
    addAbsorption(shieldHealth);
  }

  public void remove() {
    addAbsorption(-shieldHealth);
    PLAYER_UTILS.setAbsorptionCap(bukkit, 0);
  }

  /**
   * Recharge the shield to its maximum health. If the player has more absorption than the current
   * shield strength, the excess is preserved.
   */
  void recharge() {
    if (shieldHealth < parameters.maxHealth) {
      double delta = parameters.maxHealth - shieldHealth;
      logger.fine("Recharging shield: shield=" + shieldHealth + " delta=" + delta);
      shieldHealth = parameters.maxHealth;
      addAbsorption(delta);
      player.playSound(Sounds.SHIELD_RECHARGE);
    }
  }

  void damage() {
    rechargeTicks = TimeUtils.toTicks(parameters.rechargeDelay);
  }

  @Override
  public void tick(Match match, Tick tick) {
    if (rechargeTicks > 0) {
      if (--rechargeTicks == 0) {
        recharge();
      }
    } else {
      // Detect shield damage, in case it somehow happens without firing an event.
      double absorption = getAbsorption();
      if (shieldHealth > absorption) {
        logger.fine("Detected unexpected shield damage: shield="
            + shieldHealth
            + " absorption="
            + absorption);
        shieldHealth = absorption;
        damage();
      }
    }
  }

  void onEvent(EntityDamageEvent event) {
    if (event.getFinalDamage() > 0) {
      // Absorbed damage is applied to the shield before any potion effect
      double shieldDamage = -event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION);
      logger.fine(
          "Absorbing damage with shield: shield=" + shieldHealth + " shieldDamage=" + shieldDamage);
      shieldHealth = Math.max(0, shieldHealth - shieldDamage);

      damage();
    }
  }

  /**
   * If the effect being added is a new absorption effect, which should go on top of the shield.
   * Changing an already active effect doesn't add any more absorption.
   */
  boolean isStacking(PotionEffectAddEvent event) {
    return PotionEffects.ABSORPTION.equals(event.getEffect().getType())
        && !bukkit.hasPotionEffect(PotionEffects.ABSORPTION);
  }

  void onEvent(PotionEffectAddEvent event) {
    if (isStacking(event)) {
      int amplifier = event.getEffect().getAmplifier();
      PLAYER_UTILS.setAbsorptionAfterAddition(
          bukkit, getAbsorption() + 4 * (1 + amplifier), amplifier);
    }
  }

  void onEvent(PotionEffectRemoveEvent event) {
    // Taking away the effect's absorption should not eat into the shield, nor restore lost hearts
    if (PotionEffects.ABSORPTION.equals(event.getEffect().getType())) {
      int amplifier = event.getEffect().getAmplifier();
      double absorption = getAbsorption();
      double remaining =
          Math.max(Math.min(shieldHealth, absorption), absorption - 4 * (1 + amplifier));
      logger.fine("Absorption " + amplifier + " effect removed: shield=" + shieldHealth
          + " remaining=" + remaining);
      PLAYER_UTILS.setAbsorptionAfterRemoval(bukkit, remaining, amplifier);
    }
  }
}
