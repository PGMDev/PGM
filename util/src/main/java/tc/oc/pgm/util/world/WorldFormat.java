package tc.oc.pgm.util.world;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public enum WorldFormat {
  /** A CraftBukkit world folder, with a {@code level.dat} at its root */
  LEGACY(List.of("level.dat", "region", "entities", "poi", "data", "DIM-1", "DIM1", "dimensions")),
  /** A Paper per-dimension folder, without a {@code level.dat} */
  DIMENSION(List.of(
      "region",
      "entities",
      "poi",
      "data/minecraft/game_rules.dat",
      "data/minecraft/maps",
      "data/minecraft/weather.dat",
      "data/minecraft/world_border.dat",
      "data/minecraft/world_clocks.dat",
      "data/minecraft/world_gen_settings.dat",
      "data/paper/level_overrides.dat"));

  public static final String LEVEL_DAT = "level.dat";
  public static final String WORLD_GEN_SETTINGS = "data/minecraft/world_gen_settings.dat";

  private final List<String> files;

  WorldFormat(List<String> files) {
    this.files = files;
  }

  /**
   * @return the only files copied into a match. Leaves out {@code uid.dat}, so copies of a map can
   *     load at once, and {@code paper-world.yml}, so matches always use the server's settings
   */
  public List<String> getFiles() {
    return files;
  }

  public static WorldFormat detect(Path worldDir) {
    if (Files.isRegularFile(worldDir.resolve(LEVEL_DAT))) return LEGACY;
    if (Files.isRegularFile(worldDir.resolve(WORLD_GEN_SETTINGS))) return DIMENSION;
    return LEGACY;
  }
}
