package tc.oc.pgm.util;

import static tc.oc.pgm.util.Assert.assertTrue;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.plugin.EventExecutor;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.party.Party;
import tc.oc.pgm.api.player.MatchPlayer;

/// Extracts {@link Event} context, adapts it into the desired context type, and builds a wrapped
/// {@link EventExecutor} which can use the context. Several steps in the process are supplied by
/// the user, like which contexts they support, the adapter to their type, and the handler.
///
/// The entire process for using this API is the following:
/// ```java
/// class YourClass {
///   // Create a cache with your supported context types. Should be static and reused.
///   static final EventHandles.Cache CACHE = EventHandles.cache(Match.class, Player.class);
///
///   private final EventHandles.Builder<Either<Match, Player>> eventBuilder;
///
///   public YourClass() {
///     // Create an event builder, with an adapter specifying conversion
///     this.eventBuilder = CACHE.withAdapter(this::adapt);
///   }
///
///   // Your adapter turns the generic context Object into your desired type.
///   // obj in this case will be one of Match or Player, as set in cache.
///   private Either<Match, Player> adapt(Object obj) {
///     return switch (obj) {
///       case Match m -> Either.left(m);
///       case Player p -> Either.right(p);
///       default -> throw new IllegalStateException(); // Shouldnt happen
///     }
///   }
///
///   // Example use-case for registering for a generic event class
///   private void registerEvent(Class<? extends Event> cls) {
///     // Get the generic handle, feel free to better handle empty.
///     var handle = eventBuilder.getHandle(cls).orElseThrow();
///     // Build your actual executor, the downstream gets your context
///     var eventExecutor = eventBuilder.build(cls, handle, (context, event) -> {
///       // Do whatever you please, this is your handler
///       System.out.println("context=" + context + ", event=" + event);
///     })
///     // Register your executor to bukkit's plugin manager
///     Bukkit.getServer().getPluginManager().registerEvent(cls, listener, priority, eventExecutor,
/// plugin);
///   }
/// }
/// ```
public final class EventHandles {
  private static final Logger LOGGER = Logger.getLogger("EventHandles");

  private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

  // The handle to extract from an event, tried in list order
  private static final List<HandleFinder> ALL_HANDLES = List.of(
      new HandleFinder(MatchPlayer.class, "getPlayer", "getVictim", "getCarrier"),
      new HandleFinder(Entity.class, "getPlayer"),
      new HandleFinder(Party.class, "getParty"),
      new HandleFinder(Match.class, "getMatch"),
      new HandleFinder(
          Entity.class, "getPlayer", "getEntity", "getActor", "getWhoClicked", "getVehicle"),
      new HandleFinder(World.class, "getWorld"),
      new HandleFinder(Block.class, "getBlock"),
      new HandleFinder(Location.class, "getLocation", "getSpawnLocation"));

  public static Cache cache() {
    return Cache.ALL;
  }

  public static Cache cache(Class<?>... supportedTypes) {
    return new Cache(ALL_HANDLES.stream()
        .filter(hf -> {
          for (var s : supportedTypes) {
            if (s.isAssignableFrom(hf.cls)) return true;
          }
          return false;
        })
        .toList());
  }

  /** Resolves and caches the method handle for each event class. Safe to reuse. */
  public static class Cache {
    private static final Cache ALL = new Cache(ALL_HANDLES);
    private final List<HandleFinder> supportedHandles;
    private final Map<Class<? extends Event>, Optional<MethodHandle[]>> cache =
        new ConcurrentHashMap<>();

    private Cache(List<HandleFinder> supportedHandles) {
      assertTrue(!supportedHandles.isEmpty(), "No handles that extract any requested type");
      this.supportedHandles = supportedHandles;
    }

    public Optional<MethodHandle[]> getHandle(Class<? extends Event> event) {
      return cache.computeIfAbsent(event, e -> {
        var handles = new ArrayList<MethodHandle>();
        for (HandleFinder finder : supportedHandles) finder.find(e, handles);

        if (handles.isEmpty()) {
          LOGGER.warning(e + " has no supported context handle, so it can't be filtered per match");
          return Optional.empty();
        } else {
          return Optional.of(handles.toArray(MethodHandle[]::new));
        }
      });
    }

    public <T> Builder<T> builder(Function<Object, @Nullable T> adapter) {
      return new Builder<>(this, adapter);
    }
  }

  /** Allows building {@link EventExecutor}s. Safe to reuse within the scope of adapter */
  public record Builder<T>(Cache cache, Function<Object, @Nullable T> adapter) {
    public Optional<MethodHandle[]> getHandle(Class<? extends Event> event) {
      return cache.getHandle(event);
    }

    public EventExecutor build(
        Class<? extends Event> event, MethodHandle[] handles, Downstream<T> handler) {
      return (_, e) -> {
        // Subclass events reach a parent class' listener, so the registered event class must be
        // checked before a handle resolved for it is invoked.
        if (!event.isInstance(e)) return;
        try {
          Object foundObj = null;
          for (MethodHandle methodHandle : handles) {
            var obj = methodHandle.invokeExact(e);
            // Attempt next handle, if all fail logs outside the loop
            if (obj == null) continue;
            T converted = adapter.apply(foundObj = obj);
            // For null conversions, try other handles. If all fail will call outside the loop
            if (converted == null) continue;
            handler.handle(converted, e);
            return;
          }
          if (foundObj != null) {
            // Adapter got a chance to inspect an obj. If wrong, it got to raise their own issue.
            LOGGER.finer(
                "adapter didn't find a specific context. Event=" + e + ", Handle=" + foundObj);
            handler.handle(null, e);
          } else {
            // No one got this event, its getting dropped, signal it clearly.
            LOGGER.warning("None of the context getters found a nonnull value for " + e);
          }
        } catch (Throwable t) {
          LOGGER.log(Level.SEVERE, "Error handling event " + e, t);
          // Avoid caching event exceptions
          if (t instanceof EventException evEx) throw evEx;
        }
      };
    }
  }

  @FunctionalInterface
  public interface Downstream<T> {
    void handle(T context, Event e) throws EventException;
  }

  private record HandleFinder(Class<?> cls, MethodType type, String... names) {
    private static final MethodType RESULT_TYPE = MethodType.methodType(Object.class, Event.class);

    private HandleFinder(Class<?> type, String... names) {
      this(type, MethodType.methodType(type), names);
    }

    private void find(Class<?> clazz, List<MethodHandle> found) {
      for (String name : names) {
        try {
          var method = clazz.getMethod(name);
          if (cls.isAssignableFrom(method.getReturnType()))
            found.add(LOOKUP.unreflect(method).asType(RESULT_TYPE));
        } catch (NoSuchMethodException | IllegalAccessException _) {
          // No-Op
        }
      }
    }
  }
}
