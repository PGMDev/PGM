package tc.oc.pgm.util.world;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.bukkit.World;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.util.DataVersions;
import tc.oc.pgm.util.platform.Platform;

public interface WorldStorage {
  WorldStorage WORLD_STORAGE = Platform.get(WorldStorage.class);

  @Nullable
  World createWorld(WorldCreationInfo info);

  File getWorldDirectory(String worldName, WorldFormat format);

  List<File> getWorldDirectories();

  /**
   * @return the world's data version, or {@link DataVersions#LEGACY} if it has none
   * @throws IOException if this server needs world data it cannot read
   */
  int getWorldDataVersion(Path worldDir, WorldFormat format) throws IOException;

  /** @return the newest world data version this server can load */
  int getServerDataVersion();

  List<String> getDiscardedFiles(WorldFormat format);
}
