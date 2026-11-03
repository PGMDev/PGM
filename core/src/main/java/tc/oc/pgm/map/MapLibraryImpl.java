package tc.oc.pgm.map;

import static tc.oc.pgm.api.map.MapSource.DEFAULT_VARIANT;
import static tc.oc.pgm.util.Assert.assertNotNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bukkit.ChatColor;
import org.jetbrains.annotations.Nullable;
import tc.oc.pgm.api.map.MapContext;
import tc.oc.pgm.api.map.MapInfo;
import tc.oc.pgm.api.map.MapLibrary;
import tc.oc.pgm.api.map.MapSource;
import tc.oc.pgm.api.map.VariantInfo;
import tc.oc.pgm.api.map.exception.MapException;
import tc.oc.pgm.api.map.exception.MapMissingException;
import tc.oc.pgm.api.map.factory.MapFactory;
import tc.oc.pgm.api.map.factory.MapSourceFactory;
import tc.oc.pgm.api.map.includes.MapIncludeProcessor;
import tc.oc.pgm.util.LiquidMetal;
import tc.oc.pgm.util.StringUtils;
import tc.oc.pgm.util.usernames.UsernameResolvers;

public class MapLibraryImpl implements MapLibrary {

  private final Logger logger;
  private final List<MapSourceFactory> factories;
  private final SortedMap<String, MapInfo> maps;
  private final Set<MapSource> failed;
  private final Set<MapSource> unsupported = Collections.synchronizedSet(new HashSet<>());
  private final Set<MapSource> missing = Collections.synchronizedSet(new HashSet<>());
  /** Supported copies of each map id, guarded by maps */
  private final Map<String, Map<MapSource, MapInfo>> copies = new HashMap<>();
  /** The id each copy is listed under, guarded by maps */
  private final Map<MapSource, String> copyIds = new HashMap<>();

  private final MapIncludeProcessor includes;

  public MapLibraryImpl(
      Logger logger, List<MapSourceFactory> factories, MapIncludeProcessor includes) {
    this.logger = assertNotNull(logger); // Logger should be visible in-game
    this.factories = Collections.synchronizedList(assertNotNull(factories));
    this.maps = Collections.synchronizedSortedMap(new ConcurrentSkipListMap<>());
    this.failed = Collections.synchronizedSet(new HashSet<>());
    this.includes = includes;
  }

  @Override
  public MapInfo getMap(String idOrName) {
    // Exact match
    MapInfo bySlug = getMapById(StringUtils.slugify(idOrName));
    if (bySlug != null && !bySlug.hasCustomId()) return bySlug;

    // Fuzzy match
    MapInfo byName = StringUtils.bestFuzzyMatch(
        StringUtils.normalize(idOrName), maps.values(), MapInfo::getNormalizedName);

    return byName != null ? byName : bySlug;
  }

  @Override
  public @Nullable MapInfo getMapById(String id) {
    return maps.get(id);
  }

  @Override
  public Stream<MapInfo> getMaps(@Nullable String query) {
    Stream<MapInfo> maps = this.maps.values().stream();
    if (query != null) {
      String normalized = StringUtils.normalize(query);
      maps = maps.filter(mi -> LiquidMetal.match(mi.getNormalizedName(), normalized));
    }
    return maps;
  }

  @Override
  public Iterator<MapInfo> getMaps() {
    return getMaps(null).iterator();
  }

  @Override
  public long getSize() {
    return maps.size();
  }

  @Override
  public MapIncludeProcessor getIncludeProcessor() {
    return includes;
  }

  private void logMapError(MapException err) {
    logger.log(Level.WARNING, err.getMessage(), err);
  }

  private void logMapSuccess(int fail, int ok) {
    fail = failed.size() - fail;
    ok = maps.size() - ok;

    if (fail <= 0 && ok <= 0) {
      logger.info("No new maps found");
    } else if (fail <= 0) {
      logger.info("Loaded " + ChatColor.YELLOW + ok + ChatColor.RESET + " new maps");
    } else if (ok <= 0) {
      logger.info("Failed to load " + ChatColor.YELLOW + fail + ChatColor.RESET + " maps");
    } else {
      logger.info("Loaded "
          + ChatColor.YELLOW
          + ok
          + ChatColor.RESET
          + " new maps, failed to load "
          + ChatColor.YELLOW
          + fail
          + ChatColor.RESET
          + " maps");
    }
  }

  @Override
  public CompletableFuture<?> loadNewMaps(boolean reset) {
    // Try to search new includes before searching for new maps
    includes.loadNewIncludes();

    if (reset) {
      failed.clear();
      unsupported.clear();
      missing.clear();
      this.factories.forEach(MapSourceFactory::reset);
    }

    final int oldFail = failed.size();
    final int oldOk = reset ? 0 : maps.size();

    return CompletableFuture.runAsync(UsernameResolvers::startBatch)
        .thenRunAsync(() -> {
          // First ensure loadNewSources is called for all factories, this may take some time
          // (eg: Git pull)
          List<Stream<MapSource>> mapSources = factories.parallelStream()
              .map(s -> s.loadNewSources(this::logMapError))
              .collect(Collectors.toList());

          if (reset) {
            // Doing full reset; add all known maps to be re-loaded
            mapSources.add(listedCopies().stream());
          } else {
            // Not a full reset; reload failed & modified maps
            final Set<MapSource> failedSources;
            synchronized (failed) {
              failedSources = Set.copyOf(failed);
            }
            mapSources.add(failedSources.stream());

            mapSources.add(listedCopies().stream().filter(source -> {
              if (failedSources.contains(source)) return false;
              try {
                return source.checkForUpdates();
              } catch (MapMissingException e) {
                logMapError(e);
                unlistMissing(source);
                return false;
              }
            }));

            final List<MapSource> unsupportedSources;
            synchronized (unsupported) {
              unsupportedSources = List.copyOf(unsupported);
            }
            mapSources.add(unsupportedSources.stream().filter(source -> {
              try {
                return source.checkForUpdates();
              } catch (MapMissingException e) {
                logMapError(e);
                unlistMissing(source);
                return false;
              }
            }));

            final List<MapSource> missingSources;
            synchronized (missing) {
              missingSources = List.copyOf(missing);
            }
            mapSources.add(missingSources.stream().filter(source -> {
              try {
                source.checkForUpdates(); // Throws if the files are still missing
              } catch (MapMissingException e) {
                return false;
              }
              missing.remove(source);
              return true;
            }));
          }

          // Finally load all the maps
          final Set<MapSource> sources;
          try (Stream<MapSource> stream = mapSources.stream().flatMap(Function.identity())) {
            sources = stream.collect(Collectors.toCollection(LinkedHashSet::new));
          }
          sources.parallelStream()
              .unordered()
              .forEach(s -> this.loadMapSafe(s, null, null, sources));
        })
        .thenRunAsync(() -> logMapSuccess(oldFail, oldOk))
        .thenRunAsync(UsernameResolvers::endBatch);
  }

  @Override
  public CompletableFuture<MapContext> loadExistingMap(String id) {
    return CompletableFuture.supplyAsync(() -> {
      final Map<MapSource, MapContext> reloaded = new HashMap<>();
      MapSource last = null;
      while (true) {
        final MapInfo info = getMapById(id);
        if (info == null) {
          throw new RuntimeException(new MapMissingException(
              id,
              last == null
                  ? "Unable to find map from id (was it deleted?)"
                  : unsupported.contains(last)
                      ? "Unable to reload map, as it no longer supports this server"
                      : "Unable to load map, as its files or variant went missing"));
        }

        final MapSource source = info.getSource();
        // The context is softly held, so prefer one reloaded here
        final MapContext kept = reloaded.get(source);
        final MapContext context = kept != null ? kept : info.getContext();
        boolean updated = false;
        try {
          if (context != null && !failed.contains(source)) {
            // Don't recheck a context reloaded here, as a future mtime always looks updated
            if (kept != null) return context;
            updated = source.checkForUpdates();
            if (!updated) return context;
          }
        } catch (MapMissingException e) {
          logMapError(e);
          unlistMissing(source);
          last = source;
          continue;
        }

        if (reloaded.containsKey(source) && failed.contains(source)) {
          throw new RuntimeException(
              new MapMissingException(id, "Unable to reload map, as it failed to load"));
        }
        if (failed.contains(source)) {
          logger.info(ChatColor.GREEN + "Retrying map that failed to load");
        } else if (updated) {
          logger.info(ChatColor.GREEN + "Map changes detected, reloading");
        } else {
          logger.fine("Reloading map that was evicted from memory");
        }
        final MapContext loaded = loadMapSafe(source, null, id, Set.of());
        // The map may have been renamed, so its old id no longer resolves
        if (loaded != null
            && loaded.getInfo().isServerSupported()
            && !id.equals(loaded.getInfo().getId())
            && getMapById(id) == null) {
          return loaded;
        }
        reloaded.put(source, loaded);
        last = source;
      }
    });
  }

  private List<MapSource> listedCopies() {
    synchronized (maps) {
      return List.copyOf(copyIds.keySet());
    }
  }

  /** Lists a source's map under its id, or unlists it if null */
  private void setCopy(MapSource source, @Nullable MapInfo info) {
    synchronized (maps) {
      final String oldId = copyIds.remove(source);
      if (oldId != null) {
        final Map<MapSource, MapInfo> old = copies.get(oldId);
        old.remove(source);
        if (old.isEmpty()) copies.remove(oldId);
      }
      if (info != null) {
        copyIds.put(source, info.getId());
        copies.computeIfAbsent(info.getId(), k -> new LinkedHashMap<>()).put(source, info);
        offerNewest(info.getId());
      }
      if (oldId != null && (info == null || !oldId.equals(info.getId()))) offerNewest(oldId);
    }
  }

  private void unlistMissing(MapSource source) {
    failed.remove(source);
    unsupported.remove(source);
    if (DEFAULT_VARIANT.equals(source.getVariantId())) missing.add(source);
    setCopy(source, null);
  }

  private void reoffer(MapSource source) {
    synchronized (maps) {
      final String id = copyIds.get(source);
      if (id != null) offerNewest(id);
    }
  }

  private void offerNewest(String id) {
    final Map<MapSource, MapInfo> found = copies.get(id);
    MapInfo newest = null;
    boolean newestOk = false;
    if (found != null) {
      for (MapInfo copy : found.values()) {
        // Prefer copies that loaded, then the newest version, then the copy listed last
        final boolean ok = !failed.contains(copy.getSource());
        if (newest == null
            || (ok && !newestOk)
            || (ok == newestOk && !copy.getVersion().isOlderThan(newest.getVersion()))) {
          newest = copy;
          newestOk = ok;
        }
      }
    }
    if (newest != null) maps.put(id, newest);
    else maps.remove(id);
  }

  private MapContext loadMap(
      MapSource source,
      @Nullable Map<String, VariantInfo> variants,
      @Nullable String mapId,
      Set<MapSource> separate)
      throws MapException {
    final MapContext context;
    try (final MapFactory factory = new MapFactoryImpl(logger, source, variants, includes)) {
      context = factory.load();

      // We're not loading a specific map id, and we're not on a variant, load variants
      if (variants == null && mapId == null && DEFAULT_VARIANT.equals(source.getVariantId())) {
        var foundVariants = context.getInfo().getVariants();
        for (String variantId : foundVariants.keySet()) {
          if (DEFAULT_VARIANT.equals(variantId)) continue;
          final MapSource variant = source.asVariant(variantId);
          // Skip variants already being loaded on their own
          if (!separate.contains(variant)) loadMapSafe(variant, foundVariants, null, Set.of());
        }
      }

    } catch (MapMissingException e) {
      unlistMissing(source);
      throw e;
    } catch (MapException e) {
      failed.add(source);
      unsupported.remove(source);
      reoffer(source);
      throw e;
    } catch (Throwable t) {
      failed.add(source);
      unsupported.remove(source);
      reoffer(source);
      throw new MapException(
          source, null, "Unhandled " + t.getClass().getName() + ": " + t.getMessage(), t);
    }
    failed.remove(source);
    missing.remove(source);

    MapInfo info = context.getInfo();
    // Only if from a supported version, add it to our library
    if (info.isServerSupported()) {
      unsupported.remove(source);
      setCopy(source, info);
    } else {
      // Re-add, as an equal source would otherwise keep its outdated read times
      unsupported.remove(source);
      unsupported.add(source);
      setCopy(source, null);
    }

    return context;
  }

  private @Nullable MapContext loadMapSafe(
      MapSource source,
      @Nullable Map<String, VariantInfo> variants,
      @Nullable String mapId,
      Set<MapSource> separate) {
    try {
      return loadMap(source, variants, mapId, separate);
    } catch (MapException e) {
      logMapError(e);
    }
    return null;
  }
}
