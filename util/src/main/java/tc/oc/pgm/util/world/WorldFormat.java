package tc.oc.pgm.util.world;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import tc.oc.pgm.util.Version;

public enum WorldFormat {
  /** A CraftBukkit world folder, with a {@code level.dat} at its root */
  LEGACY(List.of("level.dat", "region", "entities", "poi", "data", "DIM-1", "DIM1", "dimensions")),
  /** A Paper per-dimension folder, without a {@code level.dat} */
  DIMENSION(List.of("region", "entities", "poi", "data"));

  public static final Version DIMENSION_MIN_VERSION = new Version(26, 1, 0);

  public static final String LEVEL_DAT = "level.dat";
  public static final String WORLD_GEN_SETTINGS = "data/minecraft/world_gen_settings.dat";
  /** The files that decide a world's format and data version */
  public static final List<String> DATA_FILES = List.of(LEVEL_DAT, WORLD_GEN_SETTINGS);

  private final List<String> files;

  WorldFormat(List<String> files) {
    this.files = files;
  }

  /**
   * @return the only files copied into a match, without {@code uid.dat} so copies of a map can load
   *     at once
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
