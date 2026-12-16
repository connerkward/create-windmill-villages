package io.github.connerkward.canaltowns.windmill;

import io.github.connerkward.canaltowns.*;
import io.github.connerkward.tradewindlib.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The windmill hill's footpaths: dirt path laid on the real ground (after the beard) along the lane up the hill, the track
 * behind the mills and the stubs to each mill door. Only natural ground (grass, dirt, sand, gravel...) is turned into path;
 * plants on it are cleared; a hollow under a path cell (cave roof, overhang) is filled so the path sits on solid ground. Where
 * a lane, track or stub meets water, {@link HillBridges} plans a footbridge from the real blocks of each chunk as it is
 * placed (DECISIONS 2026-12-09): plank deck, stair ramps, fence rails, log posts, or a dry detour. No terrain adjustment.
 * Pieces saved before bridges (only {@code cells}) keep the old straight-cell behaviour.
 */
public final class HillPathPiece extends StructurePiece implements PieceBeardifierModifier, io.github.connerkward.tradewindlib.AddonPiece {
    private final long[] cells;   // legacy: packed BlockPos (x, 0, z) of every path cell
    private final long[] segs;    // lane / track / stub lines: packed (x, 0, z) from, to, from, to ...
    private final int[] mills;    // the mill boxes the path avoids: minX, minY, minZ, maxX, maxZ per mill
    private final String style;   // palette id for the bridge materials

    HillPathPiece(List<BlockPos[]> segs, List<BoundingBox> mills, String style, BoundingBox box) {
        super(WindmillVillages.HILL_PATH.get(), 0, box);
        this.cells = new long[0];
        this.segs = segs.stream().flatMap(s -> java.util.stream.Stream.of(s[0], s[1])).mapToLong(p -> BlockPos.asLong(p.getX(), 0, p.getZ())).toArray();
        this.mills = mills.stream().flatMapToInt(b -> java.util.stream.IntStream.of(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxZ())).toArray();
        this.style = style;
    }

    public HillPathPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(WindmillVillages.HILL_PATH.get(), tag);
        this.cells = tag.getLongArray("cells");
        this.segs = tag.getLongArray("segs");
        this.mills = tag.getIntArray("mills");
        this.style = tag.contains("style") ? tag.getString("style") : "plains";
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.put("cells", new LongArrayTag(cells));
        tag.put("segs", new LongArrayTag(segs)); tag.put("mills", new IntArrayTag(mills)); tag.putString("style", style);
    }

    private Set<Block> bridgeBlocks() {
        return Set.of(Palettes.block(style, "planks", Blocks.OAK_PLANKS), Palettes.block(style, "fence", Blocks.OAK_FENCE),
                Palettes.block(style, "log", Blocks.OAK_LOG), Palettes.block(style, "stairs", Blocks.OAK_STAIRS));
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox chunkBox,
                            ChunkPos chunkPos, BlockPos pivot) {
        long[] laid = cells;
        if (segs.length > 0) {
            List<BlockPos[]> sl = new java.util.ArrayList<>();
            for (int i = 0; i + 1 < segs.length; i += 2) sl.add(new BlockPos[]{BlockPos.of(segs[i]), BlockPos.of(segs[i + 1])});
            List<BoundingBox> ml = new java.util.ArrayList<>();
            for (int i = 0; i + 4 < mills.length; i += 5) ml.add(new BoundingBox(mills[i], mills[i + 1], mills[i + 2], mills[i + 3], mills[i + 1] + 1, mills[i + 4]));
            HillBridges.Plan plan = HillBridges.plan(sl, new LevelTerrain(level, bridgeBlocks()), ml, chunkBox);
            if (plan.wetCells() > 0 || plan.pos().length > 0)
                CanalTowns.LOG.info("[canaltowns] hill path chunk {}: {} path cells over water before bridging, {} bridges (longest {}), {} detours, {} bridge blocks",
                        chunkPos, plan.wetCells(), plan.bridges(), plan.longest(), plan.detours(), plan.pos().length);
            bridges(level, chunkBox, plan);
            laid = plan.cells().stream().filter(c -> {
                for (BoundingBox b : ml) if (b.isInside(new BlockPos(c.getX(), b.minY(), c.getZ()))) return false;
                return true;
            }).mapToLong(BlockPos::asLong).toArray();
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (long c : laid) {
            int x = BlockPos.getX(c), z = BlockPos.getZ(c);
            if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) continue;
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
            m.set(x, y, z);
            BlockState s = level.getBlockState(m);
            // plants on top of the ground: step down to the ground under them
            while (y > level.getMinBuildHeight() && (s.canBeReplaced() || s.is(Blocks.SNOW)) && s.getFluidState().isEmpty()) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
                y--; m.setY(y); s = level.getBlockState(m);
            }
            if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.PODZOL)
                    || s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.MYCELIUM)) {
                level.setBlock(m, Blocks.DIRT_PATH.defaultBlockState(), 2);
            } else if (s.is(Blocks.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.STONE) || s.is(Blocks.ANDESITE)
                    || s.is(Blocks.DIORITE) || s.is(Blocks.GRANITE) || s.is(Blocks.TUFF)) {
                level.setBlock(m, Blocks.GRAVEL.defaultBlockState(), 2);
            }
            // the path must sit on solid ground: fill a hollow (cave roof, overhang) under it with dirt
            if (level.getBlockState(m).is(Blocks.DIRT_PATH) || level.getBlockState(m).is(Blocks.GRAVEL)) {
                BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
                for (int d = 1; d <= 6; d++) {
                    q.set(x, y - d, z);
                    BlockState b = level.getBlockState(q);
                    if (!b.isAir() && b.getFluidState().isEmpty() && !b.canBeReplaced()) break;
                    level.setBlock(q, Blocks.DIRT.defaultBlockState(), 2);
                }
            }
            // keep the walking space free of plants (not of buildings)
            clearHead(level, m, null);
        }
    }

    /** Two blocks of headroom above a path cell or deck: plants and natural ground left over it (an overhang, a dirt or podzol lump, a stone
     *  slab, leaves) are cut away; builder blocks (planks, logs, masonry, fences) never are. {@code keep}: the bridge's own blocks. */
    private static void clearHead(WorldGenLevel level, BlockPos feet, Map<Long, Byte> keep) {
        for (int d = 1; d <= 2; d++) {
            BlockPos up = feet.above(d);
            if (keep != null && keep.containsKey(up.asLong())) continue;
            BlockState a = level.getBlockState(up);
            if (a.isAir() || !a.getFluidState().isEmpty()) continue;
            if (a.canBeReplaced() || a.is(Blocks.SNOW) || a.is(Blocks.DIRT) || a.is(Blocks.GRASS_BLOCK) || a.is(Blocks.PODZOL) || a.is(Blocks.COARSE_DIRT)
                    || a.is(Blocks.ROOTED_DIRT) || a.is(Blocks.DIRT_PATH) || a.is(Blocks.PACKED_MUD) || a.is(Blocks.MUD) || a.is(Blocks.GRAVEL)
                    || a.is(Blocks.SAND) || a.is(Blocks.STONE) || a.is(Blocks.ANDESITE) || a.is(Blocks.DIORITE) || a.is(Blocks.GRANITE) || a.is(Blocks.TUFF)
                    || a.is(Blocks.STONE_SLAB) || a.is(net.minecraft.tags.BlockTags.LEAVES) || a.is(net.minecraft.tags.BlockTags.REPLACEABLE_BY_TREES))
                level.setBlock(up, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    /** The footbridge blocks of this chunk: planks, stairs, fences (joined to neighbouring fences and posts) and log posts. */
    private void bridges(WorldGenLevel level, BoundingBox chunkBox, HillBridges.Plan plan) {
        long[] bpos = plan.pos(); byte[] bkind = plan.kind();
        if (bpos.length == 0) return;
        Map<Long, Byte> all = new HashMap<>();
        for (int i = 0; i < bpos.length; i++) all.put(bpos[i], bkind[i]);
        BlockState planks = Palettes.state(style, "planks", Blocks.OAK_PLANKS), fence = Palettes.state(style, "fence", Blocks.OAK_FENCE),
                log = Palettes.state(style, "log", Blocks.OAK_LOG), stairs = Palettes.state(style, "stairs", Blocks.OAK_STAIRS);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < bpos.length; i++) {
            int x = BlockPos.getX(bpos[i]), y = BlockPos.getY(bpos[i]), z = BlockPos.getZ(bpos[i]);
            if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) continue;
            m.set(x, y, z);
            byte k = bkind[i];
            BlockState st;
            if (k == HillBridges.PLANKS) st = planks;
            else if (k == HillBridges.LOG) st = log;
            else if (k == HillBridges.BEAM_X || k == HillBridges.BEAM_Z) {
                st = log;
                if (st.hasProperty(BlockStateProperties.AXIS)) st = st.setValue(BlockStateProperties.AXIS, k == HillBridges.BEAM_X ? Direction.Axis.X : Direction.Axis.Z);
            }
            else if (k == HillBridges.FENCE) {
                st = fence;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    Byte n = all.get(BlockPos.asLong(x + d.getStepX(), y, z + d.getStepZ()));
                    if (n != null && (n == HillBridges.FENCE || n == HillBridges.LOG)) {
                        var prop = switch (d) { case NORTH -> BlockStateProperties.NORTH; case SOUTH -> BlockStateProperties.SOUTH;
                            case EAST -> BlockStateProperties.EAST; default -> BlockStateProperties.WEST; };
                        if (st.hasProperty(prop)) st = st.setValue(prop, true);
                    }
                }
            } else {
                st = stairs;
                if (st.hasProperty(StairBlock.FACING)) st = st.setValue(StairBlock.FACING, Direction.from2DDataValue(k - HillBridges.STAIR));
            }
            level.setBlock(m, st, 2);
            // clear plants / snow standing in the walking space above a deck or stair
            if (k == HillBridges.PLANKS || k >= HillBridges.STAIR && k < HillBridges.BEAM_X) clearHead(level, m, all);
        }
    }

    @Override public BoundingBox getBeardifierBox() { return getBoundingBox(); }
    @Override public TerrainAdjustment getTerrainAdjustment() { return TerrainAdjustment.NONE; }
    @Override public int getGroundLevelDelta() { return 0; }
}
