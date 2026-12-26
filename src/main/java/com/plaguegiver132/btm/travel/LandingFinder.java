package com.plaguegiver132.btm.travel;

import java.util.Optional;

import com.plaguegiver132.btm.universe.Planet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Finds safe ground to land on, or builds a 3x3 obsidian platform when there is none. */
public final class LandingFinder {
    private static final int RADIUS = 16;

    private LandingFinder() {}

    /** Returns the block-centred feet position to teleport to. */
    public static Vec3 find(ServerLevel level, Planet planet, MinecraftServer server) {
        BlockPos spawn = server.overworld().getSharedSpawnPos();
        int x = planet.landing().map(Planet.Landing::x).orElse(spawn.getX());
        int z = planet.landing().map(Planet.Landing::z).orElse(spawn.getZ());
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight();
        Optional<Integer> y = planet.landing().flatMap(Planet.Landing::y);
        if (y.isPresent()) {
            // Clamped so the platform and the space above it stay inside the build height.
            BlockPos feet = new BlockPos(x, Mth.clamp(y.get(), minY + 1, maxY - 3), z);
            return safe(level, feet) ? Vec3.atBottomCenterOf(feet) : platform(level, feet.below());
        }
        int topY = Math.min(minY + level.getLogicalHeight(), maxY) - 2;
        // Level#getSeaLevel is hardcoded to 63 in 1.21.1; the generator knows the dimension's real sea level.
        int seaLevel = level.getChunkSource().getGenerator().getSeaLevel();
        return find(level, x, z, RADIUS, topY, minY + 1, Mth.clamp(seaLevel, minY + 1, maxY - 4));
    }

    /**
     * Searches columns in square rings out to {@code radius} around x/z, each from feet y {@code topY} down to
     * {@code bottomY}; the first safe spot wins. In a dimension with open sky, a first pass accepts only spots that see
     * the sky. If none is safe, builds the platform with its top at {@code platformY}.
     */
    public static Vec3 find(ServerLevel level, int x, int z, int radius, int topY, int bottomY, int platformY) {
        // Without the sky pass, a cave in the centre column beats the surface one column over.
        Vec3 spot = level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling()
                ? search(level, x, z, radius, topY, bottomY, true) : null;
        if (spot == null) spot = search(level, x, z, radius, topY, bottomY, false);
        return spot != null ? spot : platform(level, new BlockPos(x, platformY, z));
    }

    private static Vec3 search(ServerLevel level, int x, int z, int radius, int topY, int bottomY, boolean needSky) {
        BlockPos.MutableBlockPos feet = new BlockPos.MutableBlockPos();
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    // getBlockState loads (and generates) the chunk through level.getChunk, so no explicit force-load is needed.
                    for (int y = topY; y >= bottomY; y--) {
                        if (safe(level, feet.set(x + dx, y, z + dz)) && (!needSky || level.canSeeSky(feet))) return Vec3.atBottomCenterOf(feet);
                    }
                }
            }
        }
        return null;
    }

    /** Whether {@code feet} is dry, harmless, two blocks high and on solid ground. */
    public static boolean safe(ServerLevel level, BlockPos feet) {
        BlockPos ground = feet.below();
        BlockState state = level.getBlockState(ground);
        return state.isFaceSturdy(level, ground, Direction.UP) && state.getFluidState().isEmpty() && !hazard(state)
                && open(level, feet) && open(level, feet.above());
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty() && !hazard(state);
    }

    // Lava is not listed: it is a fluid, which safe() and open() already reject. The last four have no collision
    // shape, so open() would otherwise accept them as feet or head space.
    private static boolean hazard(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.COBWEB) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE);
    }

    private static Vec3 platform(ServerLevel level, BlockPos top) {
        for (BlockPos pos : BlockPos.betweenClosed(top.offset(-1, 0, -1), top.offset(1, 3, 1))) {
            level.setBlockAndUpdate(pos, (pos.getY() == top.getY() ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState());
        }
        return Vec3.atBottomCenterOf(top.above());
    }
}
