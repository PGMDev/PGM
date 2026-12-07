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
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapIndex;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.PGM;

public class PGMServerLevel extends ServerLevel {
  /// Determines whether the loaded world has been upgraded from a legacy (<1.13) version
  private final boolean pgm$isLegacy;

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
      ChunkGenerator gen,
      BiomeProvider biomeProvider,
      SavedDataStorage savedDataStorage,
      PaperWorldLoader.LoadedWorldData loadedWorldData,
      boolean pgm$isLegacy) {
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
    this.pgm$isLegacy = pgm$isLegacy;
  }

  // Redirect all map operations to world-level storage
  @Nullable
  @Override
  public MapItemSavedData getMapData(@NonNull MapId mapId) {
    // Paper start - Call missing map initialize event and set id
    final SavedDataStorage storage = getDataStorage();

    final Optional<SavedData> cacheEntry = storage.cache.get(MapItemSavedData.type(mapId));
    if (cacheEntry == null) { // Cache did not contain, try to load and may init
      final MapItemSavedData mapData =
          storage.get(MapItemSavedData.type(mapId)); // get populates the cache
      if (mapData != null) { // map was read, init it and return
        mapData.id = mapId;
        new org.bukkit.event.server.MapInitializeEvent(mapData.mapView).callEvent();
        return mapData;
      }

      return null; // Map does not exist, reading failed.
    }
    // Cache entry exists, update it with the id ref and return.
    if (cacheEntry.orElse(null) instanceof final MapItemSavedData mapItemSavedData) {
      mapItemSavedData.id = mapId;
      return mapItemSavedData;
    }

    return null;
    // Paper end - Call missing map initialize event and set id
  }

  @Override
  public void setMapData(@NonNull MapId mapId, MapItemSavedData data) {
    // CraftBukkit start
    data.id = mapId;
    org.bukkit.event.server.MapInitializeEvent event =
        new org.bukkit.event.server.MapInitializeEvent(data.mapView);
    event.callEvent();
    // CraftBukkit end
    getDataStorage().set(MapItemSavedData.type(mapId), data);
  }

  @Override
  public @NonNull MapId getFreeMapId() {
    return getDataStorage().computeIfAbsent(MapIndex.TYPE).getNextMapId();
  }

  // Allow command blocks to be disabled via config
  @Override
  public boolean isCommandBlockEnabled() {
    if (!PGM.get().getConfiguration().allowCommandBlocks()) return false;
    return super.isCommandBlockEnabled();
  }

  public boolean pgm$isLegacy() {
    return this.pgm$isLegacy;
  }
}
