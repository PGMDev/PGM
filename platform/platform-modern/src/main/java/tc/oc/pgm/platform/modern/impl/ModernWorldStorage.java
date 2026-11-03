package tc.oc.pgm.platform.modern.impl;

import static tc.oc.pgm.util.platform.Supports.Variant.PAPER;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftServer;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.platform.modern.util.ModernWorldLoader;
import tc.oc.pgm.platform.modern.util.PgmKeys;
import tc.oc.pgm.util.DataVersions;
import tc.oc.pgm.util.platform.Supports;
import tc.oc.pgm.util.world.WorldCreationInfo;
import tc.oc.pgm.util.world.WorldFormat;
import tc.oc.pgm.util.world.WorldStorage;

@Supports(value = PAPER, minVersion = "26.1.2")
public class ModernWorldStorage implements WorldStorage {
  /** Constant from LevelStorageSource, sounds way too high (104mb) but better than unbounded */
  public static final long MAX_HEAP = 104857600L;

  private static final String DUMMY_WORLD = "dummy";

  @Override
  public @Nullable World createWorld(WorldCreationInfo info) {
    return ModernWorldLoader.createWorld(info);
  }

  private static Path getDimensionPath(String worldName) {
    var console = ((CraftServer) Bukkit.getServer()).getServer();
    return console.storageSource.getDimensionPath(PgmKeys.dimensionKey(worldName));
  }

  @Override
  public File getWorldDirectory(String worldName, WorldFormat format) {
    return switch (format) {
      case DIMENSION -> getDimensionPath(worldName).toFile();
      case LEGACY -> new File(Bukkit.getServer().getWorldContainer(), worldName);
    };
  }

  @Override
  public List<File> getWorldDirectories() {
    // Probe a non-existent dimension to get the dimension root folder
    var dimensionRoot = getDimensionPath(DUMMY_WORLD).getParent().toFile();
    return List.of(dimensionRoot, Bukkit.getServer().getWorldContainer());
  }

  @Override
  public int getWorldDataVersion(Path worldDir) {
    try {
      var tag = switch (WorldFormat.detect(worldDir)) {
        case DIMENSION -> readCompressed(worldDir.resolve(WorldFormat.WORLD_GEN_SETTINGS));
        case LEGACY ->
          readCompressed(worldDir.resolve(WorldFormat.LEVEL_DAT)).getCompoundOrEmpty("Data");
      };
      return NbtUtils.getDataVersion(tag, DataVersions.LEGACY);
    } catch (Throwable ignored) {
      // In case we cannot read the world's data, return a constant
      return DataVersions.LEGACY;
    }
  }

  @Override
  public boolean isWorldSupported(Path worldDir) {
    return getWorldDataVersion(worldDir) <= Bukkit.getUnsafe().getDataVersion();
  }

  private static CompoundTag readCompressed(Path file) throws IOException {
    return NbtIo.readCompressed(file, NbtAccounter.create(MAX_HEAP));
  }
}
