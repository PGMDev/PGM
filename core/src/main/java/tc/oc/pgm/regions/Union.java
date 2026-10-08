package tc.oc.pgm.regions;

import com.google.common.collect.Iterators;
import java.util.Iterator;
import org.bukkit.util.BlockVector;
import org.bukkit.util.Vector;
import tc.oc.pgm.api.region.Region;
import tc.oc.pgm.util.block.BlockVectorSet;

public class Union extends CompositeRegion {
  // Shared by all worlds using this region, must not capture any height limits
  private IteratorFactory iteratorFactory;

  public Union(Region... regions) {
    super(regions);
  }

  public static Region of(Region... regions) {
    return switch (regions.length) {
      case 0 -> EmptyRegion.INSTANCE;
      case 1 -> regions[0];
      default -> new Union(regions);
    };
  }

  @Override
  protected Union rebuild(Region[] regions) {
    return new Union(regions);
  }

  @Override
  public boolean contains(Vector point) {
    for (Region region : this.regions) {
      if (region.getStatic().contains(point)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean isBlockBounded() {
    return all(Region::isBlockBounded);
  }

  @Override
  public boolean isEmpty() {
    return all(Region::isEmpty);
  }

  @Override
  public Bounds getBounds() {
    Bounds bounds = Bounds.empty();
    for (Region region : this.regions) {
      bounds = Bounds.union(bounds, region.getBounds());
    }
    return bounds;
  }

  @Override
  public Iterator<BlockVector> getBlockVectorIterator(int minY, int maxY) {
    if (iteratorFactory == null) iteratorFactory = createIteratorFactory(minY, maxY);
    return iteratorFactory.create(minY, maxY);
  }

  /**
   * Decides on the best strategy for iterating all blocks in the union. There's 3 possible
   * strategies: - Full-scan: iterate the whole region bounds, and for each block check if
   * this::contains. - Pros: Always correct, no memory overhead. - Cons: is slow! for very disperse
   * cuboids this is very bad. - Child-scan: concatenate iterating each of the children. - Pros:
   * Fastest, no memory overhead. - Cons: if children overlap, you can pass through a block twice.
   * Not acceptable. - Filtered-child-scan: concatenate iterating of each child, but filter by
   * visited. - Pros: Always correct, fast even for disperse cuboids - Cons: requires extra memory
   * to keep track of already visited positions. Ideally whenever possible, child scan is preferred
   * (non-overlapping children). When children overlap, pgm will pick full-scan or filtered child
   * scan based on how much emptiness exists.
   *
   * @return A factory for iterators over the region, usable with any height limits
   */
  private IteratorFactory createIteratorFactory(int minY, int maxY) {
    if (!isStatic()) return this::fullScan;

    // Checking all children are disjoint is O(n²), assume overlap and skip the check if too many.
    boolean disjoint = regions.length < 100;
    long childrenVolume = 0;
    for (int i = 0; i < regions.length; i++) {
      var bounds = regions[i].getBounds();
      childrenVolume += bounds.getBlockVolume(minY, maxY);
      for (int j = i + 1; disjoint && j < regions.length; j++) {
        if (!Bounds.disjoint(bounds, regions[j].getBounds())) disjoint = false;
      }
    }

    if (disjoint) return this::childScan;
    if (getBounds().getBlockVolume(minY, maxY) < childrenVolume * 5) return this::fullScan;

    final int sumVolume = (int) childrenVolume;
    return (min, max) -> {
      var visited = new BlockVectorSet(sumVolume);
      return Iterators.filter(childScan(min, max), visited::add);
    };
  }

  private Iterator<BlockVector> fullScan(int minY, int maxY) {
    return Iterators.filter(getBounds().getBlockIterator(minY, maxY), this::contains);
  }

  private Iterator<BlockVector> childScan(int minY, int maxY) {
    return Iterators.concat(Iterators.transform(
        Iterators.forArray(regions), r -> r.getStatic().getBlockVectorIterator(minY, maxY)));
  }

  @FunctionalInterface
  private interface IteratorFactory {
    Iterator<BlockVector> create(int minY, int maxY);
  }
}
