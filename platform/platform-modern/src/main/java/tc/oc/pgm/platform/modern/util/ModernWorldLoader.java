package tc.oc.pgm.platform.modern.util;

import static tc.oc.pgm.util.world.WorldStorage.WORLD_STORAGE;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Dynamic;
import io.papermc.paper.world.PaperWorldLoader;
import io.papermc.paper.world.migration.WorldFolderMigration;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.OptionalLong;
import java.util.logging.Level;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.worldupdate.UpgradeProgress;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.saveddata.maps.MapIndex;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.generator.CraftWorldInfo;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;
import tc.oc.pgm.util.DataVersions;
import tc.oc.pgm.util.FileUtils;
import tc.oc.pgm.util.chunk.NullChunkGenerator;
import tc.oc.pgm.util.world.WorldCreationInfo;
import tc.oc.pgm.util.world.WorldFormat;

@NullMarked
public abstract class ModernWorldLoader {

  public static @Nullable World createWorld(WorldCreationInfo info) {
    boolean terrain = info.terrain();
    try {
      return createWorld(
          new WorldCreator(info.name())
              .environment(info.environment())
              .generator(terrain ? null : NullChunkGenerator.INSTANCE)
              .seed(terrain ? info.seed() : 0),
          info.format());
    } catch (Throwable t) {
      PGM.get().getLogger().log(Level.SEVERE, "Failed to create world " + info.name(), t);
      return null;
    }
  }

  /** {@link org.bukkit.craftbukkit.CraftServer#createWorld}, with changes marked {@code PGM:} */
  private static @Nullable World createWorld(WorldCreator creator, WorldFormat format) {
    var server = (CraftServer) Bukkit.getServer();
    var console = server.getServer(); // NMS server

    // PGM: skip precondition checks

    String name = creator.name();
    ChunkGenerator chunkGenerator = creator.generator();
    BiomeProvider biomeProvider = creator.biomeProvider();

    World world = server.getWorld(name);
    // PGM: use our own namespace
    NamespacedKey worldKey = PgmKeys.worldKey(name);
    World worldByKey = server.getWorld(worldKey);
    if (world != null || worldByKey != null) {
      if (world == worldByKey) {
        return world;
      }
      throw new IllegalArgumentException("Cannot create a world with key " + worldKey + " and name "
          + name + " one (or both) already match a world that exists");
    }

    if (chunkGenerator == null) {
      chunkGenerator = server.getGenerator(name);
    }

    if (biomeProvider == null) {
      biomeProvider = server.getBiomeProvider(name);
    }

    ResourceKey<LevelStem> actualDimension = switch (creator.environment()) {
      case NORMAL -> LevelStem.OVERWORLD;
      case NETHER -> LevelStem.NETHER;
      case THE_END -> LevelStem.END;
      default ->
        throw new IllegalArgumentException("Illegal dimension (" + creator.environment() + ")");
    };

    // PGM: use our own namespace
    final ResourceKey<net.minecraft.world.level.Level> dimensionKey = PgmKeys.dimensionKey(name);
    WorldLoader.DataLoadContext context = console.worldLoaderContext;
    RegistryAccess.Frozen registryAccess = context.datapackDimensions();
    net.minecraft.core.Registry<LevelStem> contextLevelStemRegistry =
        registryAccess.lookupOrThrow(Registries.LEVEL_STEM);
    final LevelStem configuredStem =
        console.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(actualDimension);
    if (configuredStem == null) {
      throw new IllegalStateException("Missing configured level stem " + actualDimension);
    }

    // PGM: We need to read data version pre-migration
    int dataVersion = WORLD_STORAGE.getWorldDataVersion(
        WORLD_STORAGE.getWorldDirectory(name, format).toPath());

    // PGM: migrate in prepareWorld, which also recovers legacy world gen settings
    WorldGenSettings legacyWorldGenSettings =
        prepareWorld(server, name, format, actualDimension, dimensionKey);

    PaperWorldLoader.LoadedWorldData loadedWorldData =
        PaperWorldLoader.loadWorldData(console, dimensionKey, name);
    final PrimaryLevelData primaryLevelData = (PrimaryLevelData) console.getWorldData();

    // PGM: only load pre-existing worlds; return null if no WorldGenSettings found
    WorldGenSettings worldGenSettings = LevelStorageSource.readExistingSavedData(
            console.storageSource, dimensionKey, console.registryAccess(), WorldGenSettings.TYPE)
        .result()
        .orElse(legacyWorldGenSettings);
    if (worldGenSettings == null) {
      PGM.get().getLogger().severe("World " + name + " has no readable world gen settings");
      return null;
    }

    // PGM: override seed from WorldCreator
    final WorldGenSettings genSettingsFinal = new WorldGenSettings(
        worldGenSettings.options().withSeed(OptionalLong.of(creator.seed())),
        worldGenSettings.dimensions());

    // PGM: skip forceUpgrade, match worlds are short-lived copies

    long biomeZoomSeed = BiomeManager.obfuscateSeed(genSettingsFinal.options().seed());
    LevelStem customStem = genSettingsFinal.dimensions().get(actualDimension).orElse(null);
    if (customStem == null) {
      customStem = contextLevelStemRegistry.getValue(actualDimension);
    }
    if (customStem == null) {
      throw new IllegalStateException(
          "Missing level stem for world " + name + " using key " + actualDimension);
    }

    // PGM: replace dimension type for legacy worlds
    boolean legacyOverworld =
        dataVersion < DataVersions.V1_18_EXP_1 && actualDimension == LevelStem.OVERWORLD;
    if (legacyOverworld) {
      var dimHolder = console
          .registryAccess()
          .lookupOrThrow(Registries.DIMENSION_TYPE)
          .getOrThrow(PgmKeys.LEGACY_OVERWORLD);
      customStem = new LevelStem(dimHolder, customStem.generator());
    }

    WorldInfo worldInfo = new CraftWorldInfo(
        loadedWorldData.bukkitName(),
        CraftNamespacedKey.fromMinecraft(dimensionKey.identifier()),
        genSettingsFinal.options().seed(),
        primaryLevelData.enabledFeatures(),
        creator.environment(),
        customStem.type().value(),
        customStem.generator(),
        console.registryAccess(),
        loadedWorldData.uuid());
    if (biomeProvider == null && chunkGenerator != null) {
      biomeProvider = chunkGenerator.getDefaultBiomeProvider(worldInfo);
    }

    final SavedDataStorage savedDataStorage = new SavedDataStorage(
        console.storageSource.getDimensionPath(dimensionKey).resolve(LevelResource.DATA.id()),
        console.getFixerUpper(),
        console.registryAccess());
    WorldDimensions dimensions = genSettingsFinal.dimensions();
    if (legacyOverworld) {
      // PGM: keep the legacy type if this world is ever exported in the dimension format
      var stems = new HashMap<>(dimensions.dimensions());
      stems.put(actualDimension, customStem);
      dimensions = new WorldDimensions(stems);
    }
    savedDataStorage.set(
        WorldGenSettings.TYPE, new WorldGenSettings(genSettingsFinal.options(), dimensions));

    // PGM: pass PGMServerLevel so we can fix displayed maps and disable command blocks
    ServerLevel serverLevel = new PGMServerLevel(
        console,
        console.executor,
        console.storageSource,
        genSettingsFinal,
        dimensionKey,
        customStem,
        false, // PGM: force isDebug false
        biomeZoomSeed,
        ImmutableList.of(), // PGM: no spawners
        true,
        actualDimension,
        creator.environment(),
        chunkGenerator,
        biomeProvider,
        savedDataStorage,
        loadedWorldData,
        dataVersion < DataVersions.V1_13);

    // PGM: equivalent to worlds.containsKey(name.toLowerCase) in CraftServer
    if (server.getWorld(name) == null) {
      return null;
    }

    console.addLevel(serverLevel);
    console.initWorld(serverLevel, creator);

    serverLevel.setSpawnSettings(true);

    console.prepareLevel(serverLevel);

    return serverLevel.getWorld();
  }

  /** @return world gen settings recovered from the pre-migration {@code level.dat}, if any */
  private static @Nullable WorldGenSettings prepareWorld(
      CraftServer server,
      String name,
      WorldFormat format,
      ResourceKey<LevelStem> stem,
      ResourceKey<net.minecraft.world.level.Level> dimensionKey) {
    var console = server.getServer();
    Path dimensionPath = console.storageSource.getDimensionPath(dimensionKey);
    WorldGenSettings legacyWorldGenSettings = null;

    try {
      if (format == WorldFormat.LEGACY) {
        // Also runs the file fixer, which moves map data to the folder copied below
        legacyWorldGenSettings = readLegacyWorldGenSettings(console, name);

        // Paper's migration discards maps, so copy them out first
        Path maps = mapFolder(console.storageSource.parent().getLevelPath(name));
        if (Files.isDirectory(maps)) {
          FileUtils.copy(maps.toFile(), mapFolder(dimensionPath).toFile(), true);
        }

        WorldFolderMigration.migrateApiWorld(
            console.storageSource, console.registryAccess(), name, stem, dimensionKey);
      }
    } catch (IOException ex) {
      throw new RuntimeException("Failed to prepare world " + name, ex);
    }

    return legacyWorldGenSettings;
  }

  private static @Nullable WorldGenSettings readLegacyWorldGenSettings(
      DedicatedServer console, String name) {
    try (LevelStorageSource.LevelStorageAccess sourceAccess =
        console.storageSource.parent().createAccess(name)) {
      if (!sourceAccess.hasWorldData()) return null;

      Dynamic<?> levelData = sourceAccess.getUnfixedDataTagWithFallback();
      Dynamic<?> fixedLevelData =
          DataFixers.getFileFixer().fix(sourceAccess, levelData, new UpgradeProgress());
      Dynamic<?> registryLevelData =
          RegistryOps.injectRegistryContext(fixedLevelData, console.registryAccess());

      return registryLevelData
          .get("WorldGenSettings")
          .read(WorldGenSettings.CODEC)
          .result()
          .orElse(null);
    } catch (IOException | RuntimeException ex) {
      PGM.get()
          .getLogger()
          .log(Level.WARNING, "Failed to read legacy world gen settings for " + name, ex);
      return null;
    }
  }

  private static Path mapFolder(Path root) {
    return MapIndex.TYPE
        .id()
        .resolveAgainst(root.resolve(LevelResource.DATA.id()))
        .getParent();
  }
}
