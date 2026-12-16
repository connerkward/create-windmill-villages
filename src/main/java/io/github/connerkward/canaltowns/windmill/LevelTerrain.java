package io.github.connerkward.canaltowns.windmill;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The real blocks as a {@link HillBridges.Terrain}: per column, the topmost ground or water (air, plants, leaves and the bridge's
 * own materials are looked through, so a column reads the same before and after a deck is built over it) and the solid floor
 * under any water. Streams, ponds and rivers that other mods add after the noise stage are seen here and nowhere earlier.
 * A worldgen region is 3x3 chunks: columns outside it are "not readable" and read as dry.
 */
final class LevelTerrain implements HillBridges.Terrain {
    private final WorldGenLevel level;
    private final Set<Block> own;
    private final Map<Long, int[]> cache = new HashMap<>();

    LevelTerrain(WorldGenLevel level, Set<Block> bridgeBlocks) { this.level = level; this.own = bridgeBlocks; }

    @Override public boolean readable(int x, int z) {
        if (level instanceof ServerLevel) return true;
        try { return level.hasChunk(x >> 4, z >> 4); } catch (RuntimeException e) { return false; }
    }

    private int[] col(int x, int z) {
        return cache.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            int min = level.getMinBuildHeight();
            int y = Math.min(level.getMaxBuildHeight() - 1, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) + 6);
            BlockState s = null;
            for (; y > min; y--) {
                m.set(x, y, z); s = level.getBlockState(m);
                boolean skip = s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty()) || s.is(BlockTags.LEAVES) || own.contains(s.getBlock());
                if (!skip) break;
            }
            int surface = y + 1, floor = surface;
            if (s != null && s.getFluidState().is(FluidTags.WATER)) {
                for (; y > min; y--) {
                    m.set(x, y, z); s = level.getBlockState(m);
                    if (!s.getFluidState().is(FluidTags.WATER) && !(s.canBeReplaced() && s.getFluidState().isEmpty())) break;
                }
                floor = y + 1;
            }
            return new int[]{surface, floor};
        });
    }

    @Override public int surface(int x, int z) { return col(x, z)[0]; }
    @Override public int floor(int x, int z) { return col(x, z)[1]; }
}
