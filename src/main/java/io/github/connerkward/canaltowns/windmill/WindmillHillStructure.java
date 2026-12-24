package io.github.connerkward.canaltowns.windmill;

import com.mojang.serialization.MapCodec;
import io.github.connerkward.canaltowns.*;
import io.github.connerkward.tradewindlib.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Windmill hill village (DECISIONS 2026-12-06 11:15, Conner: "a windmill hill plains village that has lots of create
 * windmills going up the side of the hill"; 2026-12-07: generated like normal villages, at a random chance). A
 * {@code #minecraft:village} structure in the {@code minecraft:villages} set: on a plains/meadow cell whose ground
 * rises 12..45 blocks over 130 blocks in one direction, with no water on the way, the biome's own village (its start
 * pool, through vanilla jigsaw: town centre, houses, streets, villagers, golem) is laid at the foot and 5..9 kit mills
 * (tools/windmill-hill/kit; plain sails, stock Create speed, no glass) climb the slope on alternating sides of a
 * footpath, sails facing downhill. Fewer than 5 mills fit = no windmill hill here (the cell falls through to an
 * ordinary village; "no windmill hill rather than a scarred one").
 */
public final class WindmillHillStructure extends Structure implements CoarseExistence {
    public static final MapCodec<WindmillHillStructure> CODEC = simpleCodec(WindmillHillStructure::new);
    static final int MIN_MILLS = 3, MAX_MILLS = 6, LENGTH = 130, RISE_MIN = 12, RISE_MAX = 45;

    public WindmillHillStructure(StructureSettings settings) { super(settings); }

    /** Mills-only mode (/canaltowns mills): the existing village's piece boxes; no village of its own is laid, the mill
     *  terrace starts where the slope leaves that village (DECISIONS 2026-12-07: windmill sites are natural village
     *  cells, so the hand-placed hill climbs beside the village already there instead of overlapping it). */
    /** Mills-only mode: the structure id of that existing village (for example another village mod's village_taiga), so the mills take its palette. */

    @Override public StructureType<?> type() { return WindmillVillages.WINDMILL_HILL.get(); }

    /** Vanilla generate restated, as for the canal town (CanalTownStructure#generate). */
    @Override
    public StructureStart generate(net.minecraft.core.RegistryAccess access, net.minecraft.world.level.chunk.ChunkGenerator gen,
            net.minecraft.world.level.biome.BiomeSource biomes, net.minecraft.world.level.levelgen.RandomState random,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates, long seed,
            ChunkPos chunk, int references, net.minecraft.world.level.LevelHeightAccessor height,
            java.util.function.Predicate<Holder<Biome>> validBiome) {
        GenerationContext ctx = new GenerationContext(access, gen, biomes, random, templates, seed, chunk, height, validBiome);
        Optional<GenerationStub> stub = findValidGenerationPoint(ctx);
        if (stub.isPresent()) {
            StructureStart start = new StructureStart(this, chunk, references, stub.get().getPiecesBuilder().build());
            if (start.isValid()) {
                // this class restates Structure.generate, so Tradewind Lib's razed-village hook (a Structure.generate inject) never sees it: call it here
                try {
                    StructureStart razed = io.github.connerkward.tradewindlib.RazedGen.maybe(this, start, access, gen, random, templates, seed, chunk, references, height);
                    if (razed != null) return razed;
                } catch (RuntimeException e) {
                    WindmillVillages.LOG.warn("razed village overlay skipped: {}", e.toString());
                }
                return start;
            }
        }
        return StructureStart.INVALID_START;
    }

    private record Mill(MillPiece.Kind kind, Rotation rot, BlockPos origin, BlockPos entry, BoundingBox box) {}
    private record Hill(BlockPos foot, int ux, int uz, List<Mill> mills, List<Mill> extras, BlockPos junction, List<BlockPos> chain, List<BlockPos[]> stubs) {}

    @Override
    public boolean coarseExists(GenerationContext ctx) {
        WorldgenRandom roll = new WorldgenRandom(new LegacyRandomSource(0L));
        roll.setLargeFeatureWithSalt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z, 0x3111a1);
        if (roll.nextDouble() >= WindmillVillages.chance()) return false;
        if (CanalTowns.MILLS_BESIDE.get() != null) return true;
        int fx = ctx.chunkPos().getMiddleBlockX(), fz = ctx.chunkPos().getMiddleBlockZ();
        Holder<Biome> biome = Site.biome(ctx, fx, ctx.chunkGenerator().getSeaLevel(), fz);
        if (!windmillBiome(biome)) return false;
        WorldgenRandom styleRandom = new WorldgenRandom(new LegacyRandomSource(0L));
        styleRandom.setLargeFeatureWithSalt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z, 0x57e1f);
        return Style.pick(ctx.registryAccess(), io.github.connerkward.tradewindlib.VillageBiome.effective(ctx, fx, fz, biome), styleRandom) != null;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        WorldgenRandom roll = new WorldgenRandom(new LegacyRandomSource(0L));
        roll.setLargeFeatureWithSalt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z, 0x3111a1);
        if (roll.nextDouble() >= WindmillVillages.chance()) return Optional.empty();
        if (CanalTowns.MILLS_BESIDE.get() != null) return millsOnly(ctx, CanalTowns.MILLS_BESIDE.get());
        int fx = ctx.chunkPos().getMiddleBlockX(), fz = ctx.chunkPos().getMiddleBlockZ();
        int sea = ctx.chunkGenerator().getSeaLevel();
        // EXISTENCE of the cell's village is decided from biomes alone (0 height samples): the chunk-middle biome at sea level must be windmill
        // country and have a village style with a start pool. Same answer in Country Roads' oracle and in real generation. Whether a HILL fits is
        // terrain: real generation searches for it (Ground budget below) and, if none fits, the cell is the plain village of that style
        // ("the cell falls through to an ordinary village", class comment); the oracle's lazy footprint does the same search.
        Holder<Biome> biome = Site.biome(ctx, fx, sea, fz);
        if (!windmillBiome(biome)) return Optional.empty();
        WorldgenRandom styleRandom = new WorldgenRandom(new LegacyRandomSource(0L));
        styleRandom.setLargeFeatureWithSalt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z, 0x57e1f);
        Style style = Style.pick(ctx.registryAccess(), io.github.connerkward.tradewindlib.VillageBiome.effective(ctx, fx, fz, biome), styleRandom);
        if (style == null) return Optional.empty();   // any village style: the mills take its palette (MM-D498; was plains only)
        String styleId = Palettes.styleId(style.village().toString(), style.palette());
        var startPool = ctx.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL).getHolder(style.start()).orElse(null);
        if (startPool == null) return Optional.empty();
        if (GorgeMemo.mode(ctx.heightAccessor()) != 0) {   // Country Roads' oracle: the position only; the footprint pass runs the real search lazily
            Lazy lazy = new Lazy();
            return Optional.of(new GenerationStub(new BlockPos(fx, sea, fz), b -> {
                Found f = lazy.get(() -> search(ctx, style, startPool, fx, fz, sea, true));
                if (f != null) emit(ctx, f, style, styleId, b);
            }));
        }
        Found f = search(ctx, style, startPool, fx, fz, sea, false);
        if (f == null) return Optional.empty();
        return Optional.of(new GenerationStub(f.position(), b -> emit(ctx, f, style, styleId, b)));
    }

    /** Memo of the lazy search for the oracle's stub (its builder may run twice: veto box, footprint). */
    private static final class Lazy {
        private Found f; private boolean done;
        synchronized Found get(java.util.function.Supplier<Found> s) { if (!done) { f = s.get(); done = true; } return f; }
    }

    /** A found start: the vanilla village pieces, and the hill if one fits (null = plain village). */
    private record Found(BlockPos position, List<StructurePiece> village, Hill hill) {}

    /** Hard bound on distinct ground columns one start reads (deterministic: a per-start set, independent of any cache). */
    static final int MAX_SAMPLES = 1200;

    /**
     * Real search for one start. Order: cheap rise prefilter (17 columns: the cell's middle + each of 16 directions' far end; a direction that
     * fails it fails {@link #tryDirection} anyway, so the verdict is unchanged), then the village jigsaw, then the hill search over the
     * surviving directions, all sharing one {@link Ground} capped at {@link #MAX_SAMPLES}. {@code lenient}: no hill is fine (plain village).
     */
    private static Found search(GenerationContext ctx, Style style, Holder<net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool> startPool, int fx, int fz, int sea, boolean lenient) {
        Ground g = new Ground(ctx, MAX_SAMPLES);
        boolean[] pass = new boolean[16];
        int fy;
        try {
            fy = g.h(fx, fz);
            if (fy <= sea && !lenient) return null;
            boolean any = false;
            for (int d = 0; d < 16; d++) {
                double a = Math.PI * 2 * d / 16;
                int rise = g.h(fx + (int) Math.round(Math.cos(a) * LENGTH), fz + (int) Math.round(Math.sin(a) * LENGTH)) - fy;
                pass[d] = rise >= RISE_MIN && rise <= RISE_MAX;
                any |= pass[d];
            }
            if (!any && !lenient) return null;
        } catch (Ground.Exceeded e) { return null; }
        Optional<GenerationStub> v = JigsawPlacement.addPieces(ctx, startPool, Optional.empty(), 6, new BlockPos(fx, 0, fz), false,
                Optional.of(Heightmap.Types.WORLD_SURFACE_WG), 80, PoolAliasLookup.EMPTY,
                JigsawStructure.DEFAULT_DIMENSION_PADDING, JigsawStructure.DEFAULT_LIQUID_SETTINGS);
        if (v.isEmpty()) return null;
        List<StructurePiece> village = v.get().getPiecesBuilder().build().pieces();
        List<BoundingBox> vboxes = new ArrayList<>();
        for (StructurePiece p : village) vboxes.add(p.getBoundingBox());
        Hill hill = null;
        if (fy > sea) hill = findHill(ctx, g, pass, fx, fy, fz, sea, vboxes, village.size());
        if (hill == null && !lenient) return null;
        if (hill != null) CanalTowns.LOG.debug("[canaltowns] windmill hill cell {}: foot {} up ({},{}) {} mills, village {} pieces ({}), {} ground columns", ctx.chunkPos(),
                hill.foot().toShortString(), hill.ux(), hill.uz(), hill.mills().size(), village.size(), style.village(), g.cache.size());
        return new Found(v.get().position(), village, hill);
    }

    private static void emit(GenerationContext ctx, Found f, Style style, String styleId, StructurePiecesBuilder b) {
        if (f.hill() != null) build(ctx, f.hill(), f.village(), style, styleId, b);
        else for (StructurePiece p : f.village()) b.addPiece(p);
    }

    private static Optional<GenerationStub> millsOnly(GenerationContext ctx, List<BoundingBox> existing) {
        int sea = ctx.chunkGenerator().getSeaLevel();
        int fx = ctx.chunkPos().getMiddleBlockX(), fz = ctx.chunkPos().getMiddleBlockZ();
        Holder<Biome> biome = Site.biome(ctx, fx, h(ctx, fx, fz), fz);
        if (!windmillBiome(biome)) return Optional.empty();   // the village itself must stand in windmill country
        WorldgenRandom styleRandom = new WorldgenRandom(new LegacyRandomSource(0L));
        styleRandom.setLargeFeatureWithSalt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z, 0x57e1f);
        Style style = Style.pick(ctx.registryAccess(), io.github.connerkward.tradewindlib.VillageBiome.effective(ctx, fx, fz, biome), styleRandom);
        if (style == null) return Optional.empty();
        String beside = CanalTowns.MILLS_BESIDE_ID.get();
        String styleId = Palettes.styleId(beside != null ? beside : style.village().toString(), style.palette());
        List<BoundingBox> vboxes = new ArrayList<>(existing), rayBoxes = new ArrayList<>();
        for (BoundingBox b : existing) rayBoxes.add(b.inflatedBy(3 + MillSpacing.MIN_GAP));
        Hill best = null;
        for (int d = 0; d < 16; d++) {
            double a = Math.PI * 2 * d / 16, ux = Math.cos(a), uz = Math.sin(a);
            int te = -1;                                   // where the ray leaves the village (plus a 6-block margin)
            for (int t = 0; t <= 240 && te < 0; t += 2) {
                int x = fx + (int) Math.round(ux * t), z = fz + (int) Math.round(uz * t);
                boolean in = false;
                for (BoundingBox b : rayBoxes) if (x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ()) { in = true; break; }
                if (!in) te = t + 6;
            }
            if (te < 0) continue;
            int footX = fx + (int) Math.round(ux * (te - 20)), footZ = fz + (int) Math.round(uz * (te - 20));   // path starts at t=20 = the village edge
            int fy = h(ctx, footX, footZ);
            if (fy <= sea) continue;
            Hill hill = tryDirection(ctx, new Ground(ctx, Integer.MAX_VALUE), footX, fy, footZ, sea, ux, uz, vboxes, existing.size());
            if (hill != null && (best == null || hill.mills().size() > best.mills().size()
                    || (hill.mills().size() == best.mills().size() && meanFloor(hill) > meanFloor(best)))) best = hill;   // ties: the higher ground
        }
        if (best == null) return Optional.empty();
        Hill hill = best;
        CanalTowns.LOG.info("[canaltowns] mills beside village {}: foot {} up ({},{}) {} mills", ctx.chunkPos(),
                hill.foot().toShortString(), hill.ux(), hill.uz(), hill.mills().size());
        return Optional.of(new GenerationStub(hill.foot(), b -> build(ctx, hill, List.of(), style, styleId, b)));
    }

    private static double meanFloor(Hill h) {
        double s = 0; for (Mill m : h.mills()) s += m.entry().getY();
        return h.mills().isEmpty() ? 0 : s / h.mills().size();
    }

    /** One direction of findHill: rise RISE_MIN..RISE_MAX over LENGTH, dry, MIN_MILLS+ mills on the crest clear of vboxes; else null. */
    private static Hill tryDirection(GenerationContext ctx, Ground g, int fx, int fy, int fz, int sea, double ux, double uz, List<BoundingBox> vboxes, int villageSize) {
        int top = g.h(fx + (int) Math.round(ux * LENGTH), fz + (int) Math.round(uz * LENGTH));
        int rise = top - fy;
        if (rise < RISE_MIN || rise > RISE_MAX) return null;
        int prev = fy;
        for (int t = 10; t <= LENGTH; t += 10) {
            int x = fx + (int) Math.round(ux * t), z = fz + (int) Math.round(uz * t);
            int y = g.h(x, z);
            if (y <= sea + 1 || y < prev - 4) return null;
            if (!windmillBiome(Site.biome(ctx, x, y, z))) return null;   // every stretch of the hill climbs through windmill biomes
            for (int s = -30; s <= 30; s += 30) {
                int sx = x + (int) Math.round(-uz * s), sz = z + (int) Math.round(ux * s);
                if (g.h(sx, sz) <= sea + 1) return null;
                Holder<Biome> b = Site.biome(ctx, sx, y, sz);
                if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_OCEAN)) return null;
            }
            prev = Math.max(prev, y);
        }
        return layout(ctx, g, fx, fy, fz, sea, ux, uz, vboxes, villageSize);
    }

    /** Open, windy farmland only (DECISIONS 2026-12-08): the {@code tradewind_canal_villages:has_structure/windmill_hill} biome tag, also what windmill_hill.json's "biomes" reads. */
    static final net.minecraft.tags.TagKey<Biome> WINDMILL_BIOMES = net.minecraft.tags.TagKey.create(Registries.BIOME, CanalTowns.id("has_structure/windmill_hill"));

    static boolean windmillBiome(Holder<Biome> b) { return b.is(WINDMILL_BIOMES); }

    private static int h(GenerationContext ctx, int x, int z) {
        return ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState());
    }

    /** Memoised ground heights: the crest search samples the same columns many times. Counts distinct columns and throws past {@code cap}. */
    private static final class Ground {
        static final class Exceeded extends RuntimeException {
            Exceeded() { super(null, null, false, false); }
        }
        private final GenerationContext ctx;
        private final int cap;
        final java.util.HashMap<Long, Integer> cache = new java.util.HashMap<>();
        Ground(GenerationContext ctx, int cap) { this.ctx = ctx; this.cap = cap; }
        int h(int x, int z) {
            long k = BlockPos.asLong(x, 0, z);
            Integer v = cache.get(k);
            if (v != null) return v;
            if (cache.size() >= cap) throw new Exceeded();
            int y = WindmillHillStructure.h(ctx, x, z);
            cache.put(k, y);
            return y;
        }
    }

    /** The best of 16 directions whose ground climbs RISE_MIN..RISE_MAX over LENGTH, dry, with room for MIN_MILLS+ mills on the crest. */
    private static Hill findHill(GenerationContext ctx, Ground g, boolean[] pass, int fx, int fy, int fz, int sea, List<BoundingBox> vboxes, int villageSize) {
        Hill best = null;
        for (int d = 0; d < 16; d++) {
            if (!pass[d]) continue;
            double a = Math.PI * 2 * d / 16;
            Hill hill;
            try { hill = tryDirection(ctx, g, fx, fy, fz, sea, Math.cos(a), Math.sin(a), vboxes, villageSize); }
            catch (Ground.Exceeded e) { dbg("sample budget " + MAX_SAMPLES + " reached at direction " + d); break; }
            if (hill != null && (best == null || hill.mills().size() > best.mills().size())) best = hill;
        }
        return best;
    }

    // ---- layout (DECISIONS 2026-12-08 21:10, Conner: "the way your windmills are laid out is not realstic. lay out better.")
    // Real mill sites (Consuegra and Campo de Criptana: one line along the ridge crest; Mykonos Kato Mili: a row on the headland
    // facing the north wind; Kinderdijk: regular spacing along one waterway; English post and smock mills: on the highest ground
    // by the village): few mills, on the highest open ground, one line along the crest, spaced several sail-diameters apart,
    // every sail facing one world direction, one track behind the line, one lane down to the village, a miller's house and a
    // granary at the lane end.
    static final int LAT_MAX = 64, T_LO = 34, T_HI = 132;
    static final double SPACING = 2.4;   // centre spacing in sail-diameters (the sails of neighbours never overlap or shadow)

    private static int sailR(MillPiece.Kind k) { return k == MillPiece.TOWER ? 8 : k == MillPiece.SMOCK ? 9 : 4; }

    /** Mill count by village size (vanilla villages run ~15..40 pieces): 3..6. */
    static int millsFor(int villageSize) { return Math.max(MIN_MILLS, Math.min(MAX_MILLS, 1 + villageSize / 6)); }

    static void dbg(String m) { CanalTowns.LOG.debug("[canaltowns] windmill layout: {}", m); }

    private record Sited(Mill mill, int s, int t) {}

    // ---- slope layout: the pre-0.2.8 look (Conner 2026-12-09 10:42, windmill-22-58: "i kinda like how this looks tho. maybe include
    // this layout but reduce number of windmills / make sure they are not blocking each other"): one footpath straight up the
    // slope, mills alternating left and right of it, sails facing downhill. Back as a layout option with 3..4 mills and a rule:
    //  - spacing (MillSpacing): centres at least 2.5 x the larger sail diameter apart (diameter = 2 x sailR + 1);
    //  - wake: wind comes from the sail side, so the wake runs behind a mill (uphill). No mill may stand in another's wake: within
    //    4 diameters behind it AND closer to its wind axis than the two sail radii + 2. Sail discs never overlap either.
    static final int SLOPE_MAX = 4;

    private static final MillPiece.Kind[] SLOPE_ORDER = {MillPiece.TOWER, MillPiece.SMALL, MillPiece.SMOCK, MillPiece.SMALL};

    private static Hill slopeLayout(Ground g, int fx, int fy, int fz, int sea, double ux, double uz, List<BoundingBox> vboxes, int villageSize) {
        Direction down = Direction.getNearest(-ux, 0, -uz), wind = down;
        Rotation rot = MillPiece.rotationFor(down);
        int want = Math.min(SLOPE_MAX, millsFor(villageSize));
        List<Mill> out = new ArrayList<>(); List<double[]> centres = new ArrayList<>(); List<Integer> ts = new ArrayList<>();
        int side = 1;
        for (int t = 24; t <= LENGTH + 10 && out.size() < want; t += 4) {
            MillPiece.Kind k = SLOPE_ORDER[out.size() % SLOPE_ORDER.length];
            for (int attempt = 0; attempt < 2; attempt++, side = -side) {
                int off = side * (8 + Math.max(k.sx(), k.sz()) / 2);
                double cx = fx + ux * t - uz * off, cz = fz + uz * t + ux * off;
                int ex = (int) Math.round(cx + ux * k.sz() / 2.0), ez = (int) Math.round(cz + uz * k.sz() / 2.0);
                BlockPos entry = new BlockPos(ex, g.h(ex, ez), ez);
                BlockPos origin = MillPiece.originFor(k, rot, entry);
                BoundingBox box = MillPiece.box(k, rot, origin);
                int floor = origin.getY() + MillPiece.FLOOR_Y;
                if (spread(g, box, floor) > 7) continue;
                if (g.h((int) Math.round(cx), (int) Math.round(cz)) <= sea + 1) continue;
                double mx = (box.minX() + box.maxX()) / 2.0, mz = (box.minZ() + box.maxZ()) / 2.0;
                boolean clash = false;
                for (int i = 0; i < out.size() && !clash; i++)
                    clash = out.get(i).box().intersects(box.inflatedBy(3)) || !MillSpacing.clear(sailR(out.get(i).kind()), centres.get(i)[0], centres.get(i)[1], sailR(k), mx, mz, wind);
                if (!clash && MillSpacing.villageTooClose(vboxes, box, floor)) clash = true;
                if (clash) continue;
                out.add(new Mill(k, rot, origin, entry, box)); centres.add(new double[]{mx, mz}); ts.add(t);
                side = -side;
                break;
            }
        }
        if (out.size() < MIN_MILLS) { dbg("slope layout: only " + out.size() + " mills"); return null; }
        int topT = 0;
        for (int t : ts) topT = Math.max(topT, t);
        List<BlockPos[]> stubs = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            int t = (int) Math.round((out.get(i).entry().getX() - fx) * ux + (out.get(i).entry().getZ() - fz) * uz);
            BlockPos sp = new BlockPos((int) Math.round(fx + ux * t), out.get(i).entry().getY(), (int) Math.round(fz + uz * t));
            stubs.add(new BlockPos[]{sp, out.get(i).entry()});
            topT = Math.max(topT, t);
        }
        BlockPos junction = new BlockPos((int) Math.round(fx + ux * topT), fy, (int) Math.round(fz + uz * topT));
        return new Hill(new BlockPos(fx, fy, fz), (int) Math.round(ux * 1000), (int) Math.round(uz * 1000), out, List.of(), junction, new ArrayList<>(), stubs);
    }

    /** Layout per hill: config {@code windmillLayout} crest | slope | mixed (mixed = by seed, half each). */
    private static boolean slopeFor(GenerationContext ctx) {
        String m = WindmillVillages.layout();
        if (m.equals("crest")) return false;
        if (m.equals("slope")) return true;
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.setLargeFeatureWithSalt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z, 0x51093);
        return r.nextBoolean();
    }

    private static Hill layout(GenerationContext ctx, Ground g, int fx, int fy, int fz, int sea, double ux, double uz, List<BoundingBox> vboxes, int villageSize) {
        if (slopeFor(ctx)) return slopeLayout(g, fx, fy, fz, sea, ux, uz, vboxes, villageSize);
        return crestLayout(ctx, g, fx, fy, fz, sea, ux, uz, vboxes, villageSize);
    }

    private static Hill crestLayout(GenerationContext ctx, Ground g, int fx, int fy, int fz, int sea, double ux, double uz, List<BoundingBox> vboxes, int villageSize) {
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.setLargeFeatureWithSalt(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z, 0x31ee1);
        MillPiece.Kind[] types = {MillPiece.TOWER, MillPiece.SMOCK, MillPiece.SMALL};
        MillPiece.Kind main0 = types[r.nextInt(3)];
        boolean mixed = r.nextBoolean();      // one larger mill by the lane, smaller ones along the ridge
        int want = millsFor(villageSize);
        // one wind axis per hill: the axis of the slope; the sails face the lower (open) side of the crest
        Direction axis = Direction.getNearest(ux, 0, uz);
        int cx0 = fx + (int) Math.round(ux * 110), cz0 = fz + (int) Math.round(uz * 110);
        Direction wind = g.h(cx0 + axis.getStepX() * 20, cz0 + axis.getStepZ() * 20) <= g.h(cx0 - axis.getStepX() * 20, cz0 - axis.getStepZ() * 20)
                ? axis : axis.getOpposite();
        Direction back = wind.getOpposite();
        List<Sited> best = List.of(); int bestSign = 1; MillPiece.Kind main = main0;
        // the chosen type; a hill that cannot hold it (steep or narrow crest) falls back to small mills
        for (MillPiece.Kind tryMain : new MillPiece.Kind[]{main0, MillPiece.SMALL}) {
        if (best.size() >= MIN_MILLS) break;
        main = tryMain;
        for (int sign = 1; sign >= -1; sign -= 2) {
            List<Sited> out = new ArrayList<>();
            int s = sign * (main.sx() / 2 + 5), tPrev = -1;
            while (out.size() < want && Math.abs(s) <= LAT_MAX) {
                MillPiece.Kind k = out.isEmpty() || !mixed || main == MillPiece.SMALL ? main : MillPiece.SMALL;
                Sited m = null;
                for (int shift = 0; shift <= 12 && m == null && Math.abs(s + sign * shift) <= LAT_MAX; shift += 4)
                    m = siteMill(g, k, wind, back, fx, fz, ux, uz, s + sign * shift, tPrev, sea, vboxes, out);
                if (m == null) break;
                out.add(m); tPrev = m.t();
                MillPiece.Kind nk = !mixed || main == MillPiece.SMALL ? main : MillPiece.SMALL;
                s = m.s() + sign * (int) Math.round(SPACING * (2 * sailR(k) + 1 + 2 * sailR(nk) + 1) / 2.0);
            }
            if (out.size() > best.size()) { best = out; bestSign = sign; }
        }
        }
        if (best.size() < MIN_MILLS) return null;
        List<Mill> mills = new ArrayList<>();
        for (Sited m : best) mills.add(m.mill());
        // track: behind the line, entry stub to each door; the lane meets it at J, level with the first mill's track point and
        // just outside its lateral reach, so it never crosses a sail disc
        double lx = -uz, lz = ux;
        List<BlockPos> chain = new ArrayList<>(); List<BlockPos[]> stubs = new ArrayList<>();
        for (Mill m : mills) {
            BlockPos tp = m.entry().relative(back, 3);
            chain.add(tp); stubs.add(new BlockPos[]{m.entry(), tp});
        }
        BlockPos tp0 = chain.get(0);
        int jd = bestSign * (mills.get(0).kind().sx() / 2 + 3);
        BlockPos junction = new BlockPos((int) Math.round(tp0.getX() - lx * jd), tp0.getY(), (int) Math.round(tp0.getZ() - lz * jd));
        chain.add(0, junction);
        // support buildings at the lane end, behind the track, doors toward it: miller's house, then the granary
        List<Mill> extras = new ArrayList<>();
        List<BoundingBox> taken = new ArrayList<>();
        for (BoundingBox b : vboxes) taken.add(b.inflatedBy(3));
        for (Mill m : mills) taken.add(m.box().inflatedBy(3));
        MillPiece.Kind[] sup = {MillPiece.COTTAGE, MillPiece.GRANARY};
        int lat = 0;
        for (MillPiece.Kind k : sup) {
            if (!extras.isEmpty()) lat += MillPiece.COTTAGE.sx() / 2 + k.sx() / 2 + 3;
            int off = -bestSign * lat;
            BlockPos e = new BlockPos((int) Math.round(junction.getX() + lx * off), junction.getY(), (int) Math.round(junction.getZ() + lz * off)).relative(back, 2);
            e = new BlockPos(e.getX(), g.h(e.getX(), e.getZ()), e.getZ());
            Rotation rot = MillPiece.rotationFor(back);
            BlockPos origin = MillPiece.originFor(k, rot, e);
            BoundingBox box = MillPiece.box(k, rot, origin);
            boolean clash = false;
            for (BoundingBox b : taken) if (b.intersects(box)) { clash = true; break; }
            if (clash || spread(g, box, e.getY()) > 6) continue;
            extras.add(new Mill(k, rot, origin, e, box)); taken.add(box.inflatedBy(2));
            BlockPos front = e.relative(wind, 1);
            BlockPos tp = new BlockPos(front.getX(), junction.getY(), front.getZ());
            if (off != 0) chain.add(0, tp);
            stubs.add(new BlockPos[]{e, tp});
        }
        return new Hill(new BlockPos(fx, fy, fz), (int) Math.round(ux * 1000), (int) Math.round(uz * 1000), mills, extras, junction, chain, stubs);
    }

    /** Max ground difference over the footprint's corners and centre, measured against {@code floor}. */
    private static int spread(Ground g, BoundingBox box, int floor) {
        int worst = 0;
        for (int[] c : new int[][]{{box.minX(), box.minZ()}, {box.maxX(), box.minZ()}, {box.minX(), box.maxZ()},
                {box.maxX(), box.maxZ()}, {(box.minX() + box.maxX()) / 2, (box.minZ() + box.maxZ()) / 2}})
            worst = Math.max(worst, Math.abs(g.h(c[0], c[1]) - floor));
        return worst;
    }

    /** One mill at lateral offset {@code s} on the crest: t = the highest open ground there (within 10 of the previous mill's t). */
    private static Sited siteMill(Ground g, MillPiece.Kind k, Direction wind, Direction back, int fx, int fz, double ux, double uz,
                                  int s, int tPrev, int sea, List<BoundingBox> vboxes, List<Sited> placed) {
        int lo = tPrev < 0 ? T_LO : Math.max(T_LO, tPrev - 10), hi = tPrev < 0 ? T_HI : Math.min(T_HI, tPrev + 10);
        int bt = -1, bh = Integer.MIN_VALUE;
        for (int t = lo; t <= hi; t += 3) {
            double cx = fx + ux * t - uz * s, cz = fz + uz * t + ux * s;
            int x = (int) Math.round(cx), z = (int) Math.round(cz);
            int c = g.h(x, z);
            if (c <= sea + 1) continue;
            int reach = MillSpacing.MIN_GAP + Math.max(k.sx(), k.sz()) / 2;
            boolean near = false;
            for (BoundingBox b : vboxes) if (x >= b.minX() - reach && x <= b.maxX() + reach && z >= b.minZ() - reach && z <= b.maxZ() + reach) { near = true; break; }
            if (near) continue;   // clear of the town: a crest next to the houses is no site (the exact test follows below)
            int n1 = g.h(x + 6, z), n2 = g.h(x - 6, z), n3 = g.h(x, z + 6), n4 = g.h(x, z - 6);
            int range = Math.max(Math.max(c, n1), Math.max(n2, Math.max(n3, n4))) - Math.min(Math.min(c, n1), Math.min(n2, Math.min(n3, n4)));
            int score = (c + n1 + n2 + n3 + n4) * 2 - range * 15;   // 10 x mean height - 15 x spread: high AND level (a crest or bench, not a steep face)
            if (score > bh) { bh = score; bt = t; }
        }
        if (bt < 0) { dbg("no dry crest s=" + s); return null; }
        double cx = fx + ux * bt - uz * s, cz = fz + uz * bt + ux * s;
        // sails face `wind`; the door is the back edge; the entry cell sits half the depth behind the centre
        int ex = (int) Math.round(cx + back.getStepX() * k.sz() / 2.0), ez = (int) Math.round(cz + back.getStepZ() * k.sz() / 2.0);
        BlockPos entry = new BlockPos(ex, g.h(ex, ez), ez);
        Rotation rot = MillPiece.rotationFor(wind);
        BlockPos origin = MillPiece.originFor(k, rot, entry);
        BoundingBox box = MillPiece.box(k, rot, origin);
        int floor = origin.getY() + MillPiece.FLOOR_Y;
        if (spread(g, box, floor) > 12) { dbg("spread " + spread(g, box, floor) + " s=" + s + " t=" + bt + " " + k.id()); return null; }
        // the sail disc must clear the ground in front of the mill (lowest tip is >= 5 above the floor)
        Direction side = wind.getClockWise();
        int R = sailR(k);
        for (int j = -2; j <= 2; j++) {
            int x = (int) Math.round(cx + wind.getStepX() * (k.sz() / 2.0 + 3) + side.getStepX() * j * R / 2.0);
            int z = (int) Math.round(cz + wind.getStepZ() * (k.sz() / 2.0 + 3) + side.getStepZ() * j * R / 2.0);
            if (g.h(x, z) > floor + 6) { dbg("sail clearance s=" + s + " t=" + bt); return null; }
        }
        BoundingBox grown = box.inflatedBy(3);
        for (Sited p : placed) if (p.mill().box().intersects(grown)) return null;
        if (MillSpacing.villageTooClose(vboxes, box, floor)) { dbg("village too close / below its roofs s=" + s + " t=" + bt); return null; }
        return new Sited(new Mill(k, rot, origin, entry, box), s, bt);
    }

    private static void build(GenerationContext ctx, Hill hill, List<StructurePiece> villagePieces, Style style, String styleId, StructurePiecesBuilder out) {
        long t0 = System.nanoTime();
        for (StructurePiece p : villagePieces) out.addPiece(p);
        int village = villagePieces.size();
        // razed village (MM-D538, Tradewind Lib's roll): the mills are ruins of themselves when the windmill flag is on, intact when it is off
        boolean ruined = WindmillVillages.ruinedHere(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z);
        for (Mill m : hill.mills()) out.addPiece(new MillPiece(ctx.structureTemplateManager(), m.kind(), m.origin(), m.rot(), styleId, ruined));
        for (Mill m : hill.extras()) out.addPiece(new MillPiece(ctx.structureTemplateManager(), m.kind(), m.origin(), m.rot(), styleId, ruined));
        // one lane from the village edge (20 up the slope) to the track junction, the track along the line, a stub to every door
        double ux = hill.ux() / 1000.0, uz = hill.uz() / 1000.0;
        int fx = hill.foot().getX(), fz = hill.foot().getZ();
        List<BlockPos[]> segs = new ArrayList<>();
        segs.add(new BlockPos[]{new BlockPos((int) Math.round(fx + ux * 20), 0, (int) Math.round(fz + uz * 20)), hill.junction()});
        for (int i = 1; i < hill.chain().size(); i++) segs.add(new BlockPos[]{hill.chain().get(i - 1), hill.chain().get(i)});
        segs.addAll(hill.stubs());
        List<Mill> built = new ArrayList<>(hill.mills()); built.addAll(hill.extras());
        List<BoundingBox> mboxes = new ArrayList<>();
        for (Mill m : built) mboxes.add(m.box());
        // the lane / track / stub lines and the mill boxes are saved in the piece; each chunk plans its own bridges and detours from
        // the real blocks as it is placed (streams and ponds that other mods add are not in the noise heights this start sees)
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (BlockPos[] sg : segs) for (BlockPos p : sg) { x0 = Math.min(x0, p.getX()); z0 = Math.min(z0, p.getZ()); x1 = Math.max(x1, p.getX()); z1 = Math.max(z1, p.getZ()); }
        int g = HillBridges.MAX_OFFSET + 3;
        out.addPiece(new HillPathPiece(segs, mboxes, style.palette(), new BoundingBox(x0 - g, hill.foot().getY() - 12, z0 - g, x1 + g + 1, hill.foot().getY() + RISE_MAX + 40, z1 + g + 1)));
        CanalTowns.LOG.debug("[canaltowns] windmill hill layout {} at {}: {} village pieces, {} mills + {} support, in {} ms", style.village(),
                hill.foot().toShortString(), village, hill.mills().size(), hill.extras().size(), (System.nanoTime() - t0) / 1_000_000);
    }
}
