package io.github.connerkward.canaltowns.windmill;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import io.github.connerkward.canaltowns.CanalTowns;
import org.slf4j.Logger;

/**
 * Create: Windmill Villages, split out of canal-towns (it needs canal-towns for the shared village styles, palettes, start veto and
 * keep rules). The structure, piece and template ids stay in the {@code tradewind_canal_villages} namespace, so worlds saved before
 * the split (structure start {@code tradewind_canal_villages:windmill_hill}, pieces {@code tradewind_canal_villages:mill} and
 * {@code :hill_path}) load unchanged. Config keys moved here with their names: windmillHills, windmillChance, windmillLayout.
 */
@Mod(WindmillVillages.MODID)
public final class WindmillVillages {
    public static final String MODID = "tradewind_windmill_villages";
    static final Logger LOG = LogUtils.getLogger();

    static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, CanalTowns.MODID);
    static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, CanalTowns.MODID);
    public static final DeferredHolder<StructureType<?>, StructureType<WindmillHillStructure>> WINDMILL_HILL =
            TYPES.register("windmill_hill", () -> () -> WindmillHillStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> MILL =
            PIECES.register("mill", () -> (StructurePieceType) MillPiece::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> HILL_PATH =
            PIECES.register("hill_path", () -> (StructurePieceType) HillPathPiece::new);

    static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue WINDMILL_HILLS = B
            .comment("Generate windmill hill villages (Create windmills up a plains hill) in new chunks. false = never.")
            .define("windmillHills", true);
    public static final ModConfigSpec.DoubleValue WINDMILL_CHANCE = B
            .comment("Chance that a plains village grid cell is tried as a windmill hill (0..1); the hill test runs after the roll.")
            .defineInRange("windmillChance", 0.5, 0.0, 1.0);
    public static final ModConfigSpec.ConfigValue<String> WINDMILL_LAYOUT = B
            .comment("Windmill hill layout: crest = one line along the crest, slope = alternating up the slope (3..4 mills, none in another's wake),",
                     "mixed = one or the other per hill by seed.")
            .define("windmillLayout", "mixed");
    public static final ModConfigSpec.BooleanValue RAZED = B
            .comment("Razed villages (Tradewind Lib): in a razed windmill hill village the mills stand as ruins (charred, collapsed, no sails, nothing turns).",
                     "false = the mills stay intact even in a razed village.")
            .define("razedWindmills", true);
    static final ModConfigSpec SPEC = B.build();

    public WindmillVillages(IEventBus modBus, ModContainer container) {
        TYPES.register(modBus);
        PIECES.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, SPEC);
        io.github.connerkward.tradewindlib.RazedTowns.registerOwner(RazedMills.HILL_ID, () -> true);   // the village part razes by Lib's share; only the mills have their own flag
    }

    static boolean razedOn() {
        try { return RAZED.get(); } catch (IllegalStateException e) { return true; }
    }

    static boolean ruinedHere(long seed, int cx, int cz) { return RazedMills.ruinedHere(razedOn(), seed, cx, cz); }

    /** Roll chance of a windmill hill: 1 when hand-placed, 0 while the flag is off. */
    static double chance() {
        if (CanalTowns.FORCE.get()) return 1.0;
        try { return WINDMILL_HILLS.get() ? WINDMILL_CHANCE.get() : 0.0; } catch (IllegalStateException e) { return 0.0; }
    }

    static String layout() {
        try { String m = WINDMILL_LAYOUT.get(); return m.equals("crest") || m.equals("slope") ? m : "mixed"; } catch (IllegalStateException e) { return "mixed"; }
    }
}
