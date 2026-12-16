package io.github.connerkward.canaltowns.windmill;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Footbridges for the windmill hill's footpaths (DECISIONS 2026-12-09, Conner: "windmill roads could benefit from small
 * bridges across water (currently paths just fall into water between windmills)."). Plans, at layout time and from the
 * noise heights, every place a lane / track / stub crosses water: a crossing wider than 8 is first routed around the
 * water when a dry route is under 1.5x the straight length; otherwise a plank deck (2 wide, the track's cells) goes one
 * air block above the water, with a stair ramp where the bank is lower than the deck, fence rails (none under 3 long),
 * a log stringer from 4 long and log piles every 5 on a deck longer than 8, and a double-fence rail only where the fall beside it is over 2. Materials come from the shared palette table
 * (roles planks, stairs, fence, log). The result is plain data (positions + block kinds), stored in the path piece.
 */
final class HillBridges {
    private HillBridges() {}

    /** The real blocks at plan time: first free y above the topmost ground or water (surface), above the solid floor under any
     *  water (floor; surface - floor = water depth), and whether the column can be read at all (worldgen regions are 3x3 chunks). */
    interface Terrain { boolean readable(int x, int z); int surface(int x, int z); int floor(int x, int z); }

    static final byte PLANKS = 0, FENCE = 1, LOG = 2, STAIR = 3, BEAM_X = 8, BEAM_Z = 9;   // STAIR + Direction#get2DDataValue (the way the stair climbs)
    static final int RAMP_MAX = 10;
    static final int LONG_SPAN = 8, POST_EVERY = 5, BEAM_MIN = 4, RAIL_DROP = 2;
    static final double DETOUR_MAX = 1.5;
    static final int MAX_OFFSET = 24;   // the waypoint's sideways reach (the path piece's box is grown by this + 3)

    record Plan(List<BlockPos> cells, long[] pos, byte[] kind, int wetCells, int bridges, int detours, int longest) {}

    /** One step of a 2-wide line: the centre cell and its companion on the minor axis. */
    private record Step(int x, int z, int cx, int cz) {}

    private static List<Step> steps(List<BlockPos> pts) {
        List<Step> out = new ArrayList<>();
        for (int s = 1; s < pts.size(); s++) {
            BlockPos a = pts.get(s - 1), b = pts.get(s);
            int dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), n = Math.max(Math.abs(dx), Math.abs(dz));
            boolean major = Math.abs(dx) >= Math.abs(dz);
            for (int i = (s == 1 ? 0 : 1); i <= n; i++) {
                int x = a.getX() + (n == 0 ? 0 : (int) Math.round((double) dx * i / n)), z = a.getZ() + (n == 0 ? 0 : (int) Math.round((double) dz * i / n));
                out.add(major ? new Step(x, z, x, z + 1) : new Step(x, z, x + 1, z));
            }
        }
        if (pts.size() == 1) out.add(new Step(pts.get(0).getX(), pts.get(0).getZ(), pts.get(0).getX(), pts.get(0).getZ() + 1));
        return out;
    }

    private static boolean wet(Terrain t, int x, int z) { return t.readable(x, z) && t.surface(x, z) - t.floor(x, z) >= 1; }

    private static boolean inMill(List<BoundingBox> mills, int x, int z) {
        for (BoundingBox m : mills) if (m.isInside(new BlockPos(x, m.minY(), z))) return true;
        return false;
    }

    /** Per step: true when either of its two cells is open water (and not inside a mill, which removes its cells anyway). */
    private static boolean[] wetSteps(List<Step> st, Terrain t, List<BoundingBox> mills) {
        boolean[] w = new boolean[st.size()];
        for (int i = 0; i < w.length; i++) {
            Step s = st.get(i);
            w[i] = wet(t, s.x(), s.z()) && !inMill(mills, s.x(), s.z());   // the centre cell only: a track running beside a stream with just its companion cell wet is not a crossing
        }
        return w;
    }

    private static int longestRun(boolean[] w) {
        int best = 0, cur = 0;
        for (boolean b : w) { cur = b ? cur + 1 : 0; best = Math.max(best, cur); }
        return best;
    }

    /** The shortest dry way from a to b through one waypoint beside the straight line, under DETOUR_MAX x its length; else null. */
    private static List<Step> detour(BlockPos a, BlockPos b, Terrain t, List<BoundingBox> mills) {
        double len = Math.hypot(b.getX() - a.getX(), b.getZ() - a.getZ());
        if (len < 1) return null;
        double px = -(b.getZ() - a.getZ()) / len, pz = (b.getX() - a.getX()) / len;
        double mx = (a.getX() + b.getX()) / 2.0, mz = (a.getZ() + b.getZ()) / 2.0;
        List<Step> best = null; double bestLen = Double.MAX_VALUE;
        for (int d = 6; d <= MAX_OFFSET; d += 3) for (int sign = -1; sign <= 1; sign += 2) {
            BlockPos w = new BlockPos((int) Math.round(mx + px * d * sign), 0, (int) Math.round(mz + pz * d * sign));
            double l = Math.hypot(w.getX() - a.getX(), w.getZ() - a.getZ()) + Math.hypot(b.getX() - w.getX(), b.getZ() - w.getZ());
            if (l >= len * DETOUR_MAX || l >= bestLen) continue;
            List<Step> st = steps(List.of(a, w, b));
            boolean ok = true;
            for (Step s : st) {
                if (!t.readable(s.x(), s.z()) || !t.readable(s.cx(), s.cz()) || wet(t, s.x(), s.z()) || wet(t, s.cx(), s.cz()) || inMill(mills, s.x(), s.z()) || inMill(mills, s.cx(), s.cz())) { ok = false; break; }
            }
            if (ok) { best = st; bestLen = l; }
        }
        return best;
    }

    private static long key(int x, int y, int z) { return BlockPos.asLong(x, y, z); }

    /** @param segs each lane / track / stub as {from, to} (x and z used) */
    static Plan plan(List<BlockPos[]> segs, Terrain real, List<BoundingBox> mills, BoundingBox only) {
        // columns inside a mill's box are the mill's own blocks, placed chunk by chunk: reading them would make each chunk's plan depend on
        // which mill chunks were placed first (decks of one bridge at two levels), so they are never banks nor wet
        Terrain t = new Terrain() {
            boolean in(int x, int z) { return inMill(mills, x, z); }
            @Override public boolean readable(int x, int z) { return real.readable(x, z) && !in(x, z); }
            @Override public int surface(int x, int z) { return real.surface(x, z); }
            @Override public int floor(int x, int z) { return real.floor(x, z); }
        };
        Set<Long> pathCols = new LinkedHashSet<>();   // x,z (y = 0) of every kept path cell
        Set<Long> wetBefore = new LinkedHashSet<>();
        List<List<Step>> lines = new ArrayList<>();
        int detours = 0;
        for (BlockPos[] sg : segs) {
            if (only != null && (Math.max(sg[0].getX(), sg[1].getX()) + MAX_OFFSET + 6 < only.minX() || Math.min(sg[0].getX(), sg[1].getX()) - MAX_OFFSET - 6 > only.maxX()
                    || Math.max(sg[0].getZ(), sg[1].getZ()) + MAX_OFFSET + 6 < only.minZ() || Math.min(sg[0].getZ(), sg[1].getZ()) - MAX_OFFSET - 6 > only.maxZ())) continue;
            List<Step> st = steps(List.of(sg[0], sg[1]));
            boolean[] w = wetSteps(st, t, mills);
            for (int i = 0; i < w.length; i++) if (w[i]) for (int[] c : new int[][]{{st.get(i).x(), st.get(i).z()}, {st.get(i).cx(), st.get(i).cz()}})
                if (wet(t, c[0], c[1]) && (only == null || (c[0] >= only.minX() && c[0] <= only.maxX() && c[1] >= only.minZ() && c[1] <= only.maxZ()))) wetBefore.add(key(c[0], 0, c[1]));
            if (longestRun(w) > LONG_SPAN) {
                List<Step> d = detour(sg[0], sg[1], t, mills);
                if (d != null) { st = d; detours++; }
            }
            lines.add(st);
        }
        Map<Long, Byte> blocks = new LinkedHashMap<>();
        Set<Long> deckCols = new LinkedHashSet<>();
        List<Object[]> bridgesTodo = new ArrayList<>();   // {steps, i, j}
        List<boolean[]> wets = new ArrayList<>();
        int bridges = 0, longest = 0;
        for (List<Step> st : lines) {
            boolean[] w = wetSteps(st, t, mills);
            // merge runs separated by 1-2 dry steps: a stepping stone is not a bank
            int last = -1;
            for (int i = 0; i < w.length; i++) if (w[i]) { if (last >= 0 && i - last > 1 && i - last <= 3) for (int k = last + 1; k < i; k++) w[k] = true; last = i; }
            wets.add(w);
            for (int i = 0; i < w.length; ) {
                if (!w[i]) { i++; continue; }
                int j = i; while (j + 1 < w.length && w[j + 1]) j++;
                bridgesTodo.add(new Object[]{st, i, j, w});
                for (int k = i; k <= j; k++) { deckCols.add(key(st.get(k).x(), 0, st.get(k).z())); deckCols.add(key(st.get(k).cx(), 0, st.get(k).cz())); }
                i = j + 1;
            }
        }
        // kept path cells: every step not under a deck, not in a mill
        List<BlockPos> cells = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        for (int li = 0; li < lines.size(); li++) {
            List<Step> st = lines.get(li); boolean[] w = wets.get(li);
            for (int i = 0; i < st.size(); i++) {
                if (w[i]) continue;
                for (int[] c : new int[][]{{st.get(i).x(), st.get(i).z()}, {st.get(i).cx(), st.get(i).cz()}}) {
                    long k = key(c[0], 0, c[1]);
                    if (deckCols.contains(k) || !seen.add(k)) continue;
                    cells.add(new BlockPos(c[0], 0, c[1])); pathCols.add(k);
                }
            }
        }
        // runs whose decks touch or overlap (a stub crossing the same stream as the track) share one deck level, the highest
        int nb = bridgesTodo.size();
        int[] yds = new int[nb], grp = new int[nb];
        List<Set<Long>> cols = new ArrayList<>();
        for (int b = 0; b < nb; b++) {
            Object[] br = bridgesTodo.get(b);
            @SuppressWarnings("unchecked") List<Step> st = (List<Step>) br[0];
            int i = (Integer) br[1], j = (Integer) br[2];
            yds[b] = deckY(st, i, j, t); grp[b] = b;
            Set<Long> c = new LinkedHashSet<>();
            for (int k = i; k <= j; k++) { c.add(key(st.get(k).x(), 0, st.get(k).z())); c.add(key(st.get(k).cx(), 0, st.get(k).cz())); }
            cols.add(c);
        }
        for (boolean changed = true; changed; ) {
            changed = false;
            for (int a = 0; a < nb; a++) for (int b = a + 1; b < nb; b++) {
                if (grp[a] == grp[b] || !touch(cols.get(a), cols.get(b))) continue;
                int from = grp[b], to = grp[a];
                for (int k = 0; k < nb; k++) if (grp[k] == from) grp[k] = to;
                changed = true;
            }
        }
        int[] top = new int[nb];
        java.util.Arrays.fill(top, Integer.MIN_VALUE);
        for (int b = 0; b < nb; b++) top[grp[b]] = Math.max(top[grp[b]], yds[b]);
        for (int b = 0; b < nb; b++) {
            Object[] br = bridgesTodo.get(b);
            @SuppressWarnings("unchecked") List<Step> st = (List<Step>) br[0];
            int i = (Integer) br[1], j = (Integer) br[2]; boolean[] w = (boolean[]) br[3];
            bridge(st, i, j, w, top[grp[b]], t, blocks, deckCols, pathCols);
            bridges++; longest = Math.max(longest, j - i + 1);
        }
        long[] pos = new long[blocks.size()]; byte[] kind = new byte[blocks.size()];
        int n = 0;
        for (Map.Entry<Long, Byte> e : blocks.entrySet()) { pos[n] = e.getKey(); kind[n++] = e.getValue(); }
        return new Plan(cells, pos, kind, wetBefore.size(), bridges, detours, longest);
    }

    /** The deck block y of one run: >= 1 air over the water (the highest water top + 2), flush with the higher bank and any dry deck cell. */
    private static int deckY(List<Step> st, int i, int j, Terrain t) {
        boolean bankA = i > 0, bankB = j < st.size() - 1;
        Step first = st.get(Math.max(i - 1, 0)), lastS = st.get(Math.min(j + 1, st.size() - 1));
        bankA &= t.readable(first.x(), first.z()) && t.readable(first.cx(), first.cz());
        bankB &= t.readable(lastS.x(), lastS.z()) && t.readable(lastS.cx(), lastS.cz());
        int gA = bankA ? Math.max(t.surface(first.x(), first.z()), t.surface(first.cx(), first.cz())) - 1 : Integer.MIN_VALUE;
        int gB = bankB ? Math.max(t.surface(lastS.x(), lastS.z()), t.surface(lastS.cx(), lastS.cz())) - 1 : Integer.MIN_VALUE;
        int yw = Integer.MIN_VALUE, yDry = Integer.MIN_VALUE;
        for (int k = i; k <= j; k++) for (int[] c : new int[][]{{st.get(k).x(), st.get(k).z()}, {st.get(k).cx(), st.get(k).cz()}}) {
            if (!t.readable(c[0], c[1])) continue;
            int top = t.surface(c[0], c[1]) - 1;
            if (wet(t, c[0], c[1])) yw = Math.max(yw, top); else yDry = Math.max(yDry, top);
        }
        int yd = Math.max(Math.max(yw + 2, yDry), Math.max(gA, gB));
        if (yw == Integer.MIN_VALUE) yd = Math.max(yDry, Math.max(gA, gB));
        return yd;
    }

    private static void bridge(List<Step> st, int i, int j, boolean[] w, int yd, Terrain t, Map<Long, Byte> out, Set<Long> deckCols, Set<Long> pathCols) {
        int L = j - i + 1;
        Step first = st.get(Math.max(i - 1, 0)), lastS = st.get(Math.min(j + 1, st.size() - 1));
        boolean bankA = i > 0, bankB = j < st.size() - 1;
        bankA &= t.readable(first.x(), first.z()) && t.readable(first.cx(), first.cz());
        bankB &= t.readable(lastS.x(), lastS.z()) && t.readable(lastS.cx(), lastS.cz());
        int gA = bankA ? Math.max(t.surface(first.x(), first.z()), t.surface(first.cx(), first.cz())) - 1 : Integer.MIN_VALUE;
        int gB = bankB ? Math.max(t.surface(lastS.x(), lastS.z()), t.surface(lastS.cx(), lastS.cz())) - 1 : Integer.MIN_VALUE;
        Map<Long, Integer> idx = new HashMap<>();   // deck cell -> its step index
        for (int k = i; k <= j; k++) for (int[] c : new int[][]{{st.get(k).x(), st.get(k).z()}, {st.get(k).cx(), st.get(k).cz()}})
            idx.putIfAbsent(key(c[0], 0, c[1]), k);
        for (long k : idx.keySet()) out.put(key(BlockPos.getX(k), yd, BlockPos.getZ(k)), PLANKS);
        // ramps: stairs climbing from a bank lower than the deck
        int dx = lastS.x() - first.x(), dz = lastS.z() - first.z();
        Direction into = Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST) : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
        if (bankA) ramp(st, i - 1, -1, yd, into, t, w, out);
        if (bankB) ramp(st, j + 1, 1, yd, into.getOpposite(), t, w, out);
        // light structure (DECISIONS 2026-12-09 10:42, Conner: "overbuilt and kinda ugly"): the planks rest on the banks; a log
        // stringer under the deck's centre line from 4 long (a single beam), a log pile under it every 5 on a span over 8; a
        // double-fence rail only on a side where the fall beside the deck is over 2 (never at the ends, no wider deck, no newel posts)
        Direction dirAlong = into;
        for (Map.Entry<Long, Integer> e : idx.entrySet()) {
            int x = BlockPos.getX(e.getKey()), z = BlockPos.getZ(e.getKey()), at = e.getValue();
            boolean centre = x == st.get(at).x() && z == st.get(at).z();
            if (centre && L >= BEAM_MIN && (at > i && at < j || L > LONG_SPAN)) out.put(key(x, yd - 1, z), dirAlong.getAxis() == Direction.Axis.X ? BEAM_X : BEAM_Z);
            if (centre && L > LONG_SPAN && (at - i) % POST_EVERY == 0 && at > i && at < j && t.readable(x, z)) {
                for (int y = t.floor(x, z); y < yd - 1; y++) out.put(key(x, y, z), LOG);
            }
        }
        Set<Long> seen = new LinkedHashSet<>();
        for (Map.Entry<Long, Integer> e : idx.entrySet()) {
            int x = BlockPos.getX(e.getKey()), z = BlockPos.getZ(e.getKey());
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int rx = x + d.getStepX(), rz = z + d.getStepZ();
                long rk = key(rx, 0, rz);
                if (deckCols.contains(rk) || pathCols.contains(rk) || !seen.add(rk)) continue;
                int at = e.getValue();
                if (at == i || at == j || !t.readable(rx, rz)) continue;
                int fall = yd - (t.surface(rx, rz) - 1);   // deck block y down to the ground or water top beside it
                if (fall <= RAIL_DROP) continue;
                out.put(key(rx, yd, rz), FENCE); out.put(key(rx, yd + 1, rz), FENCE);
            }
        }
    }

    private static boolean touch(Set<Long> a, Set<Long> b) {
        for (long k : a) {
            int x = BlockPos.getX(k), z = BlockPos.getZ(k);
            for (int[] d : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (b.contains(key(x + d[0], 0, z + d[1]))) return true;
        }
        return false;
    }

    /** Stairs from the deck end out along the line, per column from the real ground there (so each chunk gets the same answer for its own
     *  columns whatever its neighbours hold): at distance k the stair block y is deck y - (k-1); it is placed while the ground top there
     *  is at or below y (planks fill any gap under it) and the ramp ends at the first column whose ground top is above y, which meets
     *  the previous stair (low side at y+0.5) within half a block. The deck is lifted to the higher bank, so k = 1 never meets a ground
     *  top over deck y + 1. */
    private static void ramp(List<Step> st, int from, int dir, int yd, Direction climb, Terrain t, boolean[] w, Map<Long, Byte> out) {
        boolean[] done = new boolean[2];
        for (int k = 1; k <= RAMP_MAX; k++) {
            int ix = from + dir * (k - 1);
            if (ix < 0 || ix >= st.size() || w[ix]) return;
            int y = yd - (k - 1);
            Step s = st.get(ix);
            int[][] cs = {{s.x(), s.z()}, {s.cx(), s.cz()}};
            for (int c = 0; c < 2; c++) {
                if (done[c] || !t.readable(cs[c][0], cs[c][1])) continue;
                int g = t.surface(cs[c][0], cs[c][1]);          // ground top: first free y above the topmost ground
                if (g > y) { done[c] = true; continue; }
                for (int f = g; f < y; f++) out.put(key(cs[c][0], f, cs[c][1]), PLANKS);
                out.put(key(cs[c][0], y, cs[c][1]), (byte) (STAIR + climb.get2DDataValue()));
            }
            if (done[0] && done[1]) return;
        }
    }
}
