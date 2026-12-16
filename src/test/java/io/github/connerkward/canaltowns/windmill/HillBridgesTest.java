package io.github.connerkward.canaltowns.windmill;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The footbridge planner on a synthetic hillside: flat land at y 64 (first free y 65), water 3 deep inside a rectangle. */
class HillBridgesTest {
    /** Land everywhere; water (surface 64 = top water block y 63, floor first-free 61) where x in [wx0, wx1] and z in [wz0, wz1]. */
    private static HillBridges.Terrain terrain(int wx0, int wx1, int wz0, int wz1) {
        return new HillBridges.Terrain() {
            boolean w(int x, int z) { return x >= wx0 && x <= wx1 && z >= wz0 && z <= wz1; }
            @Override public boolean readable(int x, int z) { return true; }
            @Override public int surface(int x, int z) { return w(x, z) ? 64 : 65; }
            @Override public int floor(int x, int z) { return w(x, z) ? 61 : 65; }
        };
    }

    private static List<BlockPos[]> seg(int x0, int z0, int x1, int z1) { List<BlockPos[]> l = new ArrayList<>(); l.add(new BlockPos[]{new BlockPos(x0, 0, z0), new BlockPos(x1, 0, z1)}); return l; }

    private static long count(HillBridges.Plan p, byte kind) { long n = 0; for (byte k : p.kind()) if (k == kind) n++; return n; }

    @Test void narrowStreamGetsLightDeckOnABeamNoRailsNoPosts() {
        // a 5-wide stream across an east-west track: path cells x 0..30, water x 12..16
        var plan = HillBridges.plan(seg(0, 0, 30, 0), terrain(12, 16, -5, 5), List.of(), null);
        assertEquals(1, plan.bridges());
        assertEquals(0, plan.detours());
        assertTrue(plan.wetCells() >= 10, "wet cells counted before bridging");
        int deckY = -1;
        for (int i = 0; i < plan.pos().length; i++) if (plan.kind()[i] == HillBridges.PLANKS && BlockPos.getX(plan.pos()[i]) == 14 && BlockPos.getZ(plan.pos()[i]) == 0) deckY = BlockPos.getY(plan.pos()[i]);
        assertTrue(deckY >= 65, "deck at " + deckY + " leaves an air block over water top y 63");
        assertEquals(0, count(plan, HillBridges.FENCE), "a 2-high fall beside the deck needs no rail");
        assertEquals(0, count(plan, HillBridges.LOG), "no posts on a short span");
        assertTrue(count(plan, HillBridges.BEAM_X) >= 3, "one log stringer under the deck");
        assertEquals(10, count(plan, HillBridges.PLANKS), "deck is the track's 2 x 5 cells, nothing wider");
        for (BlockPos c : plan.cells()) assertFalse(c.getX() >= 12 && c.getX() <= 16 && Math.abs(c.getZ()) <= 1 && c.getZ() >= 0 && c.getZ() <= 1, "path cell on water " + c);
    }

    @Test void shortHopIsPlanksOnly() {
        var plan = HillBridges.plan(seg(0, 0, 30, 0), terrain(12, 13, -5, 5), List.of(), null);
        assertEquals(1, plan.bridges());
        assertEquals(0, count(plan, HillBridges.FENCE));
        assertEquals(0, count(plan, HillBridges.LOG));
        assertEquals(0, count(plan, HillBridges.BEAM_X));
    }

    @Test void wideRiverGetsPilesEveryFiveUnderTheDeck() {
        // 14 wide, water everywhere along z (no dry way round within the detour reach)
        var plan = HillBridges.plan(seg(0, 0, 40, 0), terrain(10, 23, -200, 200), List.of(), null);
        assertEquals(1, plan.bridges());
        assertEquals(0, plan.detours());
        assertEquals(14, plan.longest());
        java.util.Set<Long> postXZ = new java.util.HashSet<>();
        int deckY = Integer.MIN_VALUE, top = Integer.MIN_VALUE;
        for (int i = 0; i < plan.pos().length; i++) {
            if (plan.kind()[i] == HillBridges.PLANKS) deckY = BlockPos.getY(plan.pos()[i]);
            if (plan.kind()[i] == HillBridges.LOG) { postXZ.add(BlockPos.asLong(BlockPos.getX(plan.pos()[i]), 0, BlockPos.getZ(plan.pos()[i]))); top = Math.max(top, BlockPos.getY(plan.pos()[i])); }
        }
        assertEquals(2, postXZ.size(), "piles " + postXZ);
        assertTrue(top < deckY - 1, "piles stop under the stringer");
        assertEquals(0, count(plan, HillBridges.FENCE));
    }

    @Test void railOnlyWhereTheFallBesideTheDeckIsOverTwo() {
        // a deep trench: stream water at y 63 but the banks beside the deck are 5 lower than the deck on one side (z > 0 ground drops away)
        HillBridges.Terrain t = new HillBridges.Terrain() {
            boolean w(int x, int z) { return x >= 12 && x <= 16 && z >= -3 && z <= 3; }
            @Override public boolean readable(int x, int z) { return true; }
            @Override public int surface(int x, int z) { return w(x, z) ? (z >= 2 ? 58 : 64) : 65; }
            @Override public int floor(int x, int z) { return w(x, z) ? 55 : 65; }
        };
        var plan = HillBridges.plan(seg(0, 0, 30, 0), t, List.of(), null);
        assertEquals(1, plan.bridges());
        assertTrue(count(plan, HillBridges.FENCE) > 0, "rail on the side with the long drop");
        for (int i = 0; i < plan.pos().length; i++) if (plan.kind()[i] == HillBridges.FENCE) assertTrue(BlockPos.getZ(plan.pos()[i]) >= 2, "rail only on the drop side");
    }

    @Test void widePondIsRoutedAroundWhenDryRouteIsShort() {
        // 12 wide pond of z -3..4 only: a waypoint beside the line is a short dry way round
        var plan = HillBridges.plan(seg(0, 0, 40, 0), terrain(10, 21, -3, 4), List.of(), null);
        assertEquals(1, plan.detours());
        assertEquals(0, plan.bridges());
        for (BlockPos c : plan.cells()) assertFalse(c.getX() >= 10 && c.getX() <= 21 && c.getZ() >= -3 && c.getZ() <= 4, "path cell in the pond " + c);
    }

    @Test void dryTrackIsUntouched() {
        var plan = HillBridges.plan(seg(0, 0, 30, 0), terrain(100, 110, 100, 110), List.of(), null);
        assertEquals(0, plan.bridges());
        assertEquals(0, plan.pos().length);
        assertEquals(62, plan.cells().size());
    }

    @Test void stairsRampUpFromALowerBank() {
        // west bank one lower than the water-level rule makes the deck: land y 64 (first free 65), deck 65 -> deck block y = max(61+... , bank 64) ; make the east land higher
        HillBridges.Terrain t = new HillBridges.Terrain() {
            boolean w(int x, int z) { return x >= 12 && x <= 15; }
            @Override public boolean readable(int x, int z) { return true; }
            @Override public int surface(int x, int z) { return w(x, z) ? 64 : (x > 15 ? 68 : 65); }
            @Override public int floor(int x, int z) { return w(x, z) ? 61 : surface(x, z); }
        };
        var plan = HillBridges.plan(seg(0, 0, 30, 0), t, List.of(), null);
        assertEquals(1, plan.bridges());
        long stairs = 0; for (byte k : plan.kind()) if (k >= HillBridges.STAIR) stairs++;
        assertTrue(stairs > 0, "ramp stairs up from the lower west bank");
    }

    @Test void touchingCrossingsShareOneDeckLevel() {
        // two tracks 2 apart cross the same stream; the east bank is higher for the southern one only
        HillBridges.Terrain t = new HillBridges.Terrain() {
            boolean w(int x, int z) { return x >= 12 && x <= 15; }
            @Override public boolean readable(int x, int z) { return true; }
            @Override public int surface(int x, int z) { return w(x, z) ? 64 : (x > 15 && z >= 2 ? 68 : 65); }
            @Override public int floor(int x, int z) { return w(x, z) ? 61 : surface(x, z); }
        };
        List<BlockPos[]> segs = seg(0, 0, 30, 0); segs.addAll(seg(0, 2, 30, 2));
        var plan = HillBridges.plan(segs, t, List.of(), null);
        assertEquals(2, plan.bridges());
        java.util.Set<Integer> ys = new java.util.HashSet<>();
        for (int i = 0; i < plan.pos().length; i++)
            if (plan.kind()[i] == HillBridges.PLANKS && BlockPos.getX(plan.pos()[i]) >= 12 && BlockPos.getX(plan.pos()[i]) <= 15 && BlockPos.getZ(plan.pos()[i]) >= 0 && BlockPos.getZ(plan.pos()[i]) <= 3) ys.add(BlockPos.getY(plan.pos()[i]));
        assertEquals(1, ys.size(), "one deck level over the stream, got " + ys);
    }

    /** A track along z beside/over a stream along z (flat banks 1 under the water top): both deck columns get a ramp stair at each end and the stairs sit at deck level next to the deck. */
    @Test void northSouthTrackBothColumnsGetRamps() {
        var plan = HillBridges.plan(seg(0, -30, 0, 30), terrain(-60, 60, -3, 3), List.of(), null);
        assertEquals(1, plan.bridges());
        java.util.Map<Long, Byte> m = new java.util.HashMap<>();
        for (int i = 0; i < plan.pos().length; i++) m.put(plan.pos()[i], plan.kind()[i]);
        int deckY = -1;
        for (int i = 0; i < plan.pos().length; i++) if (plan.kind()[i] == HillBridges.PLANKS && BlockPos.getZ(plan.pos()[i]) == 0 && BlockPos.getX(plan.pos()[i]) == 0) deckY = BlockPos.getY(plan.pos()[i]);
        assertTrue(deckY > 0);
        for (int x : new int[]{0, 1}) for (int z : new int[]{-4, 4}) {
            // the cell next to the deck end: a stair at deck level, or ground already within a block of the deck top
            Byte k = m.get(BlockPos.asLong(x, deckY, z));
            assertTrue(k != null && k >= HillBridges.STAIR || 65 >= deckY, "ramp or flush ground at x=" + x + " z=" + z + " deck " + deckY);
        }
    }
}
