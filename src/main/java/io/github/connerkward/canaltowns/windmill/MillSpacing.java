package io.github.connerkward.canaltowns.windmill;

import net.minecraft.core.Direction;

/** The slope layout's spacing and wake rule for windmills (pure geometry; DECISIONS 2026-12-09 10:42). */
final class MillSpacing {
    private MillSpacing() {}
    static final double SPACING = 2.5;   // centre distance in sail diameters (diameter = 2 x radius + 1, the larger of the pair)
    static final int WAKE_LEN = 4;       // diameters behind a mill (the way the wind goes) that no other mill may stand in

    /** Two mills with sail radii ra, rb at centres (ax,az), (bx,bz), sails facing {@code wind} (the wind comes from that side):
     *  true when neither overlaps, shadows nor blocks the other. The wake corridor is symmetric, so order does not matter. */
    static boolean clear(int ra, double ax, double az, int rb, double bx, double bz, Direction wind) {
        int diam = 2 * Math.max(ra, rb) + 1;
        double dx = bx - ax, dz = bz - az;
        if (Math.hypot(dx, dz) < SPACING * diam) return false;
        double along = dx * wind.getStepX() + dz * wind.getStepZ();
        double lat = Math.abs(dx * wind.getStepZ() - dz * wind.getStepX());
        return !(lat < ra + rb + 2 && Math.abs(along) < WAKE_LEN * diam);
    }

    // ---- windmill clearance (MM-D498, Conner 2026-12-14: "windmills should not be so close to town since logically it would block the wind")
    /** A mill stands at least this far (horizontal gap, blocks) from every village piece's bounding box. */
    static final int MIN_GAP = 16;
    /** ... and its floor is not below the top of any village piece (the roof) within this many blocks. */
    static final int ROOF_RADIUS = 32;

    /** True when {@code box} (a mill at ground {@code floor}) is too close to the village or stands below its roofs. Pure geometry. */
    static boolean villageTooClose(java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> village, net.minecraft.world.level.levelgen.structure.BoundingBox box, int floor) {
        for (net.minecraft.world.level.levelgen.structure.BoundingBox b : village) {
            double dx = Math.max(0, Math.max(b.minX() - box.maxX(), box.minX() - b.maxX()));
            double dz = Math.max(0, Math.max(b.minZ() - box.maxZ(), box.minZ() - b.maxZ()));
            double gap = Math.hypot(dx, dz);
            if (gap < MIN_GAP) return true;
            if (gap < ROOF_RADIUS && floor < b.maxY()) return true;
        }
        return false;
    }
}
