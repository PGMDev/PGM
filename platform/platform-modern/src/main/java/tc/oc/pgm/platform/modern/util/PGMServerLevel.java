package tc.oc.pgm.platform.modern.util;

import io.papermc.paper.world.PaperWorldLoader;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.CustomSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapIndex;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;

@NullMarked
public class PGMServerLevel extends ServerLevel {
  /// Determines whether the loaded world has been upgraded from a legacy (<1.13) version
  private final boolean pgmIsLegacy;

  @SuppressWarnings("DataFlowIssue")
  public PGMServerLevel(
      MinecraftServer server,
      Executor dispatcher,
      LevelStorageSource.LevelStorageAccess levelStorageAccess,
      WorldGenSettings worldGenSettings,
      ResourceKey<Level> dimension,
      LevelStem levelStem,
      boolean isDebug,
      long biomeZoomSeed,
      List<CustomSpawner> customSpawners,
      boolean tickTime,
      ResourceKey<LevelStem> typeKey,
      World.Environment env,
      @Nullable ChunkGenerator gen,
      @Nullable BiomeProvider biomeProvider,
      SavedDataStorage savedDataStorage,
      PaperWorldLoader.LoadedWorldData loadedWorldData,
      boolean pgmIsLegacy) {
    super(
        server,
        dispatcher,
        levelStorageAccess,
        worldGenSettings,
        dimension,
        levelStem,
        isDebug,
        biomeZoomSeed,
        customSpawners,
        tickTime,
        typeKey,
        env,
        gen,
        biomeProvider,
        savedDataStorage,
        loadedWorldData);
    this.setDragonFight(null);
    this.pgmIsLegacy = pgmIsLegacy;
  }

  // Redirect all map operations to world-level storage
  @Override
  public @Nullable MapItemSavedData getMapData(final MapId id) {
    // Paper start - Call missing map initialize event and set id
    final SavedDataStorage storage = getDataStorage(); // PGM: world-level storage

    final Optional<net.minecraft.world.level.saveddata.SavedData> cacheEntry =
        storage.cache.get(MapItemSavedData.type(id));
    if (cacheEntry == null) { // Cache did not contain, try to load and may init
      final MapItemSavedData mapData =
          storage.get(MapItemSavedData.type(id)); // get populates the cache
      if (mapData != null) { // map was read, init it and return
        mapData.id = id;
        new org.bukkit.event.server.MapInitializeEvent(mapData.mapView).callEvent();
        return mapData;
      }

      return null; // Map does not exist, reading failed.
    }
    // Cache entry exists, update it with the id ref and return.
    if (cacheEntry.orElse(null) instanceof final MapItemSavedData mapItemSavedData) {
      mapItemSavedData.id = id;
      return mapItemSavedData;
    }

    return null;
    // Paper end - Call missing map initialize event and set id
  }

  @Override
  public void setMapData(final MapId id, final MapItemSavedData data) {
    data.id = id; // CraftBukkit
    getDataStorage().set(MapItemSavedData.type(id), data); // PGM: world-level storage
    // Paper - Call after the map is registered, so getting the map in a listener returns it
    new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent(); // CraftBukkit
  }

  @Override
  public MapId getFreeMapId() {
    return getDataStorage().computeIfAbsent(MapIndex.TYPE).getNextMapId();
  }

  // Allow command blocks to be disabled via config
  @Override
  public boolean isCommandBlockEnabled() {
    if (!PGM.get().getConfiguration().allowCommandBlocks()) return false;
    return super.isCommandBlockEnabled();
  }

  public boolean pgmIsLegacy() {
    return this.pgmIsLegacy;
  }
}
