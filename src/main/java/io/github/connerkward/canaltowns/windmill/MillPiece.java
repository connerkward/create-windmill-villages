package io.github.connerkward.canaltowns.windmill;

import io.github.connerkward.canaltowns.*;
import io.github.connerkward.tradewindlib.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * One tools/windmill-hill/kit mill (Create windmill bearing + plain white sails + millstone; no glass, kit build gate).
 * Kit contract (kit/README.md): origin = min corner, sails on the template's north face (local z = 0), door/entry on
 * the south edge, local y {@code floorY} = 3 is the terrace top (rows 0..3 are terrace inside the template). The bearing
 * carries QueueAssembly, so the rotor assembles on its first block-entity tick; every sail block lies within one chunk
 * of the bearing (sail radius <= 10), and a block entity ticks only once its neighbour chunks are full, so the whole
 * rotor is placed by then. Terrain: the structure's beard_thin cuts the hill inside the box and banks earth under it.
 */
public final class MillPiece extends TemplateStructurePiece implements io.github.connerkward.tradewindlib.AddonPiece {
    /** id, size x/y/z, entry (door edge, floor level) in template space. kit.json 2026-12-07. */
    record Kind(String id, int sx, int sy, int sz, int ex, int ez) {}
    static final Kind TOWER = new Kind("mill_tower", 19, 26, 12, 9, 11);
    static final Kind SMOCK = new Kind("mill_smock", 21, 28, 13, 10, 12);
    static final Kind SMALL = new Kind("mill_small", 11, 17, 10, 5, 9);
    /** Support buildings of the mill site (kit cottage_miller, granary; same contract, door on the south edge). */
    static final Kind COTTAGE = new Kind("cottage_miller", 9, 13, 11, 4, 10);
    static final Kind GRANARY = new Kind("granary", 7, 12, 11, 3, 10);
    static final int FLOOR_Y = 3;

    /** Rotation that turns the template's north face (sails) toward {@code sailFace}. */
    static Rotation rotationFor(Direction sailFace) {
        return switch (sailFace) {
            case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE;
        };
    }

    /** Template origin so that the entry cell lands on {@code entryWorld} (y = the terrace top). */
    static BlockPos originFor(Kind k, Rotation rot, BlockPos entryWorld) {
        BlockPos rel = StructureTemplate.calculateRelativePosition(settings(rot), new BlockPos(k.ex(), FLOOR_Y, k.ez()));
        return entryWorld.subtract(rel);
    }

    static BoundingBox box(Kind k, Rotation rot, BlockPos origin) {
        BlockPos a = origin, b = origin.offset(StructureTemplate.calculateRelativePosition(settings(rot), new BlockPos(k.sx() - 1, k.sy() - 1, k.sz() - 1)));
        return BoundingBox.fromCorners(a, b);
    }

    /** The shared-palette style id this mill is built in ("" = the unstyled root template, saves from before MM-D498). */
    private final String style;
    /** Razed village (MM-D538): the mill stands as a ruin of itself (charred, collapsed, no bearing, no sails), built through Tradewind Lib's ruin processor. */
    private final boolean ruined;

    MillPiece(StructureTemplateManager mgr, Kind k, BlockPos origin, Rotation rot, String style, boolean ruined) {
        super(WindmillVillages.MILL.get(), 0, mgr, id(k, style, mgr), id(k, style, mgr).toString(), settings(rot, ruined, origin), origin);
        this.style = style;
        this.ruined = ruined;
    }

    public MillPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(WindmillVillages.MILL.get(), tag, ctx.structureTemplateManager(), id -> settings(Rotation.valueOf(tag.getString("Rot")), tag.getBoolean("Ruined"),
                new BlockPos(tag.getInt("TPX"), tag.getInt("TPY"), tag.getInt("TPZ"))));
        this.style = tag.getString("Style");
        this.ruined = tag.getBoolean("Ruined");
    }

    /** windmill/&lt;style&gt;/&lt;kind&gt; when that template ships (tools/windmill-hill/kit/build_kit.py --all-styles), else the plains root one. */
    private static ResourceLocation id(Kind k, String style, StructureTemplateManager mgr) {
        if (style != null && !style.isEmpty()) {
            ResourceLocation r = CanalTowns.id("windmill/" + style + "/" + k.id());
            if (mgr.get(r).isPresent()) return r;
        }
        return CanalTowns.id("windmill/" + k.id());
    }

    private static StructurePlaceSettings settings(Rotation rot) { return settings(rot, false, BlockPos.ZERO); }

    private static StructurePlaceSettings settings(Rotation rot, boolean ruined, BlockPos origin) {
        StructurePlaceSettings st = new StructurePlaceSettings().setRotation(rot).addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
        if (ruined) st.addProcessor(RuinProcessor.of(origin.asLong() % 3 == 0, origin.asLong()));
        return st;
    }

    boolean ruined() { return ruined; }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super.addAdditionalSaveData(ctx, tag);
        tag.putString("Rot", this.placeSettings.getRotation().name());
        tag.putString("Style", style);
        tag.putBoolean("Ruined", ruined);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {}
}
