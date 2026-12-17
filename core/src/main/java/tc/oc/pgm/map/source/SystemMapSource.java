package tc.oc.pgm.map.source;

import static tc.oc.pgm.util.Assert.assertNotNull;

import com.google.common.collect.Sets;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.api.map.MapSource;
import tc.oc.pgm.api.map.exception.MapMissingException;
import tc.oc.pgm.api.map.includes.MapInclude;
import tc.oc.pgm.util.FileUtils;

class SystemMapSource implements MapSource {

  private final MapRoot root;
  private final Path dir;

  private final String variant;
  private final AtomicLong lastRead;
  private final Set<MapInclude> storedIncludes;
  private volatile Map<Path, Long> worldFiles = Map.of();

  public SystemMapSource(MapRoot root, Path dir, @Nullable String variant) {
    this.root = assertNotNull(root);
    this.dir = assertNotNull(dir);
    this.variant = variant;
    this.lastRead = new AtomicLong(-1);
    this.storedIncludes = Sets.newHashSet();
  }

  private File getDirectory(String subdir) throws MapMissingException {
    final File dir = subdir == null
        ? getAbsoluteDir().toFile()
        : getAbsoluteDir().resolve(subdir).toFile();

    if (!dir.exists()) {
      throw new MapMissingException(dir.getPath(), "Unable to find map folder (was it moved?)");
    }

    if (!dir.isDirectory()) {
      throw new MapMissingException(
          dir.getPath(), "Unable to read map folder (is it a directory?)");
    }

    return dir;
  }

  private File getFile() throws MapMissingException {
    final File file = getAbsoluteXml().toFile();

    if (!file.exists()) {
      throw new MapMissingException(file.getPath(), "Unable to find map document (was it moved?)");
    }

    if (!file.isFile()) {
      throw new MapMissingException(file.getPath(), "Unable to read map document (is it a file?)");
    }

    if (!file.canRead()) {
      throw new MapMissingException(
          file.getPath(), "Unable to read map document (file permissions issue?)");
    }

    return file;
  }

  @Override
  public String getId() {
    String suffix = (variant != null ? "[" + variant + "]" : "");
    return "<" + root.getDisplayName() + ">/" + dir.toString() + suffix;
  }

  @Override
  public void downloadTo(@Nullable String worldDir, File dst, Collection<String> files)
      throws MapMissingException {
    final File src = getDirectory(worldDir);
    try {
      for (String file : files) {
        final File source = new File(src, file);
        if (source.exists()) FileUtils.copy(source, new File(dst, file), true);
      }
    } catch (IOException | IllegalArgumentException e) {
      throw new MapMissingException(dir.toString(), "Unable to copy map folder", e);
    }
  }

  @Override
  public InputStream getDocument() throws MapMissingException {
    final File file = getFile();
    try {
      return new FileInputStream(file);
    } catch (FileNotFoundException e) {
      throw new MapMissingException(file.getPath(), "Unable to read map document", e);
    } finally {
      lastRead.set(System.currentTimeMillis());
    }
  }

  @Override
  public boolean checkForUpdates() throws MapMissingException {
    final File file = getFile();

    final long read = lastRead.get();
    if (read <= 0) return false;
    if (file.lastModified() > read) return true;

    for (MapInclude include : storedIncludes) {
      if (include.getLastModified() > read) return true;
    }

    for (var world : worldFiles.entrySet()) {
      if (world.getKey().toFile().lastModified() != world.getValue()) return true;
    }
    return false;
  }

  @Override
  public String getVariantId() {
    return variant == null ? DEFAULT_VARIANT : variant;
  }

  @Override
  public MapSource asVariant(String variant) {
    if (Objects.equals(variant, this.variant)) return this;
    return new SystemMapSource(root, dir, variant);
  }

  @Override
  public int hashCode() {
    return Objects.hash(getAbsoluteDir(), variant);
  }

  @Override
  public boolean equals(Object obj) {
    if (!(obj instanceof SystemMapSource other)) return false;
    return getAbsoluteDir().equals(other.getAbsoluteDir())
        && Objects.equals(variant, other.variant);
  }

  @Override
  public String toString() {
    return "SystemMapSource{dir="
        + this.dir
        + ", variant="
        + this.variant
        + ", lastRead="
        + this.lastRead.get()
        + "}";
  }

  @Override
  public void setIncludes(Collection<MapInclude> includes) {
    this.storedIncludes.clear();
    this.storedIncludes.addAll(includes);
  }

  @Override
  public void setWorldFiles(Map<Path, Long> files) {
    this.worldFiles = Map.copyOf(files);
  }

  @Override
  public MapRoot getRoot() {
    return root;
  }

  @Override
  public Path getRelativeDir() {
    return dir;
  }
}
