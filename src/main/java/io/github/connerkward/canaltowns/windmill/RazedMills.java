package io.github.connerkward.canaltowns.windmill;

import io.github.connerkward.tradewindlib.RazedTowns;

/** Pure razed-village rules of the windmill add-on (no registry access, unit-tested). */
final class RazedMills {
    private RazedMills() {}

    /** Structure id of the windmill hill (a village-tagged start): Tradewind Lib may raze it like any village; its mills follow the mod's flag. */
    static final String HILL_ID = "tradewind_canal_villages:windmill_hill";

    /** Is the windmill hill start at this chunk razed (Lib's deterministic roll) with the flag on, so the mills are built as ruins? */
    static boolean ruinedHere(boolean flag, long seed, int cx, int cz) {
        return RazedTowns.addonRuined(flag, RazedTowns.isRazedStart(seed, cx, cz, HILL_ID));
    }
}
