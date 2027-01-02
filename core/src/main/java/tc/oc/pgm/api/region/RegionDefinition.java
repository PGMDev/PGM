package tc.oc.pgm.api.region;

import com.google.common.collect.Iterators;
import java.util.Iterator;
import org.bukkit.World;
import org.bukkit.util.BlockVector;
import tc.oc.pgm.api.filter.FilterDefinition;
import tc.oc.pgm.api.match.Match;

/** A {@link tc.oc.pgm.api.region.Region} that is not a reference */
public interface RegionDefinition extends FilterDefinition, Region {
  interface Static extends RegionDefinition, Region.Static {}

  interface HardStatic extends RegionDefinition.Static {
    @Override
    default boolean isStatic() {
      return true;
    }

    @Override
    default RegionDefinition.Static getStatic(Match match) {
      return this;
    }

    @Override
    default RegionDefinition.Static getStatic(World world) {
      return this;
    }

    @Override
    default RegionDefinition.Static getStaticImpl(Match match) {
      return this;
    }

    @Override
    default Iterator<BlockVector> getBlockVectorIterator(World world) {
      return Iterators.filter(getBounds().getBlockIterator(world), this::contains);
    }
  }

  /** Marker interface for mutable copies of a {@link RegionDefinition} */
  interface Mutable extends RegionDefinition {}

  /** Implemented by regions that can produce a mutable copy of themselves */
  interface MutableSource<T extends RegionDefinition.Mutable> {
    T asMutableCopy();
  }
}
