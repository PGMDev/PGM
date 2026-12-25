package tc.oc.pgm.hologram;

import static tc.oc.pgm.util.Assert.assertNotNull;

import net.kyori.adventure.text.Component;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.NotNull;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.time.Tick;
import tc.oc.pgm.entity.FrozenEntity;
import tc.oc.pgm.util.text.TextTranslations;

/** Epic floating text, its like a sci-fi movie! */
public class Hologram {

  private static final long REMOVED_RESPAWN_TICKS = 20;

  private final Match match;
  private final FrozenEntity frozen = new FrozenEntity();

  private Location location;
  private Component text;
  private boolean visible;

  Hologram(
      @NotNull Match match, @NotNull Location location, @NotNull Component text, boolean show) {
    assertNotNull(match, "match");
    this.match = match;
    assertNotNull(location, "location");
    this.location = location;
    assertNotNull(text, "text");
    this.text = text;

    if (show) this.show();

    this.setText(this.text);
  }

  /** Spawn in the hologram text at the previously given location, if not already spawned */
  public void show() {
    if (this.visible) return;
    this.visible = true;
    this.spawn();
  }

  private void spawn() {
    this.frozen.spawn(this.location, this::createLabelEntity);
  }

  private Entity createLabelEntity(Location location) {
    ArmorStand labelEntity = match.getWorld().spawn(location, ArmorStand.class);
    labelEntity.setVisible(false);
    labelEntity.setMarker(true);
    labelEntity.setSmall(true);
    labelEntity.setArms(false);
    labelEntity.setBasePlate(false);
    labelEntity.setCustomNameVisible(true);
    labelEntity.setCustomName(TextTranslations.translateLegacy(this.text));
    return labelEntity;
  }

  /**
   * Spawn in the hologram text at the given location, if not already spawned
   *
   * @param location the location to spawn the text at
   */
  public void show(@NotNull Location location) {
    assertNotNull(location, "location");
    this.setLocation(location);
    this.show();
  }

  /** Hide the hologram text if currently spawned */
  public void hide() {
    this.visible = false;
    this.frozen.remove();
  }

  /**
   * Set the text this hologram will display, will update the hologram if its currently spawned
   *
   * @param text the text this hologram should show
   */
  public void setText(@NotNull Component text) {
    this.text = text;
    Entity labelEntity = this.frozen.getEntity();
    if (labelEntity != null) {
      labelEntity.setCustomName(TextTranslations.translateLegacy(this.text));
    }
  }

  /**
   * Set the location of this hologram, will move the hologram if its currently spawned
   *
   * @param location the location this hologram should display at
   */
  public void setLocation(@NotNull Location location) {
    assertNotNull(location, "location");
    this.location = location;
    if (this.visible) {
      this.frozen.remove();
      this.spawn();
    }
  }

  void tick(Tick tick) {
    if (!this.visible) return;
    FrozenEntity.Status status = this.frozen.tick();
    if (status == FrozenEntity.Status.ALIVE) return;

    // Don't respawn every tick if something keeps removing it
    if (status == FrozenEntity.Status.REMOVED && tick.tick % REMOVED_RESPAWN_TICKS != 0) return;
    this.spawn();
  }

  void onChunkUnload(Chunk chunk) {
    this.frozen.unload(chunk);
  }
}
