package tc.oc.pgm.util.world;

import org.bukkit.World;

public record WorldCreationInfo(
    String name,
    World.Environment environment,
    boolean terrain,
    long seed,
    WorldFormat format,
    int dataVersion) {}
