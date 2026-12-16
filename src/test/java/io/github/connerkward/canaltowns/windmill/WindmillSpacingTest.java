package io.github.connerkward.canaltowns.windmill;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The slope layout's spacing and wake rule (WindmillHillStructure#millsClear): sails face NORTH, so the wake runs south (+z). */
class WindmillSpacingTest {
    private static boolean clear(int a, double ax, double az, int b, double bx, double bz) {
        return MillSpacing.clear(a, ax, az, b, bx, bz, Direction.NORTH);
    }

    @Test void tooCloseFails() { assertFalse(clear(8, 0, 0, 8, 30, 30)); }   // 2.5 x 17 = 42.5 needed
    @Test void farBehindPasses() { assertTrue(clear(4, 0, 0, 4, 0, 40)); }   // past 4 x 9 = 36 of wake
    @Test void directlyBehindInsideWakeFails() { assertFalse(clear(4, 0, 0, 4, 0, 30)); }
    @Test void alternatingSidesPass() { assertTrue(clear(8, -14, 0, 4, 14, 36)); }
    @Test void symmetric() { assertEquals(clear(8, 0, 0, 4, 5, 40), clear(4, 5, 40, 8, 0, 0)); }

    // MM-D498: a mill stays >= 16 from every village piece and is not below the roofs within 32
    private static final java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> TOWN =
            java.util.List.of(new net.minecraft.world.level.levelgen.structure.BoundingBox(0, 60, 0, 10, 70, 10));
    private static net.minecraft.world.level.levelgen.structure.BoundingBox mill(int x, int z) {
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(x, 60, z, x + 10, 90, z + 10);
    }
    @Test void tuckedAgainstTheHousesFails() { assertTrue(MillSpacing.villageTooClose(TOWN, mill(18, 0), 90)); }   // gap 8
    @Test void fifteenAwayFails() { assertTrue(MillSpacing.villageTooClose(TOWN, mill(25, 0), 90)); }
    @Test void sixteenAwayAboveRoofsPasses() { assertFalse(MillSpacing.villageTooClose(TOWN, mill(26, 0), 71)); }
    @Test void belowTheRoofsWithin32Fails() { assertTrue(MillSpacing.villageTooClose(TOWN, mill(26, 0), 65)); }
    @Test void lowButBeyond32Passes() { assertFalse(MillSpacing.villageTooClose(TOWN, mill(60, 0), 60)); }
}
