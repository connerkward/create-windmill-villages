package io.github.connerkward.canaltowns.windmill;

import static org.junit.jupiter.api.Assertions.*;

import io.github.connerkward.tradewindlib.RazedTowns;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** MM-D538: a windmill add-on in a razed village picks the ruin template; with the mod's flag off it stays intact. */
class RazedWindmillTest {
    @BeforeEach void share1() {
        RazedTowns.overrideSettings(new RazedTowns.Settings() {
            public boolean master() { return true; }
            public double share() { return 1.0; }
            public Pattern ids() { return Pattern.compile(".*"); }
            public double camp() { return 0; }
        });
        RazedTowns.registerOwner(RazedMills.HILL_ID, () -> true);
    }
    @AfterEach void reset() { RazedTowns.overrideSettings(null); }

    @Test void razedVillageFlagOnChoosesRuinTemplate() {
        for (int i = 0; i < 50; i++) assertTrue(RazedMills.ruinedHere(true, 42L, i, -i));
    }

    @Test void flagOffKeepsMillsIntactInRazedVillage() {
        for (int i = 0; i < 50; i++) {
            assertTrue(RazedTowns.isRazedStart(42L, i, -i, RazedMills.HILL_ID), "the village itself is razed (Lib share 1.0)");
            assertFalse(RazedMills.ruinedHere(false, 42L, i, -i));
        }
    }

    @Test void intactVillageHasIntactMills() {
        RazedTowns.overrideSettings(new RazedTowns.Settings() {
            public boolean master() { return true; }
            public double share() { return 0; }
            public Pattern ids() { return Pattern.compile(".*"); }
            public double camp() { return 0; }
        });
        assertFalse(RazedMills.ruinedHere(true, 42L, 3, 3));
    }
}
