package com.adrian.thDanmakuCraft.util.math;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Vector3f;

/**
 * Allocation-free collision tests for danmaku (called per-tick per-entity per-block).
 *
 * <p>Rotation convention is identical to the old {@code createRotationMatrix(new Vector3f(x, -y, z))}:
 * the local-to-world transform is {@code M = Rz * Rx * Ry}. {@code rotationMatrix} writes {@code M}
 * into {@code out[0..8]} row-major (m00, m01, m02, m10, ...). The world axes of the rotated shape are
 * the rows of {@code M}: (m00,m01,m02), (m10,m11,m12), (m20,m21,m22).</p>
 */
public class CollisionHelper {

    public static boolean isCollidingAABB(AABB box0, AABB box1) {
        return box1.intersects(box0);
    }

    public static boolean isCollidingAABB(Vec3 center, Vec3 scale, AABB box1) {
        return box1.intersects(new AABB(center, scale));
    }

    /** Allocation-free AABB test; {@code hx/hy/hz} are half extents (size / 2). */
    public static boolean isCollidingAABB(double cx, double cy, double cz,
                                          double hx, double hy, double hz,
                                          double minX, double minY, double minZ,
                                          double maxX, double maxY, double maxZ) {
        return cx + hx >= minX && cx - hx <= maxX
                && cy + hy >= minY && cy - hy <= maxY
                && cz + hz >= minZ && cz - hz <= maxZ;
    }

    public static boolean isCollidingSphereBox(Vec3 center, double radius, AABB box) {
        double nearestX = Mth.clamp(center.x, box.minX, box.maxX);
        double nearestY = Mth.clamp(center.y, box.minY, box.maxY);
        double nearestZ = Mth.clamp(center.z, box.minZ, box.maxZ);
        double dx = center.x - nearestX;
        double dy = center.y - nearestY;
        double dz = center.z - nearestZ;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /** Allocation-free sphere vs box (clamped nearest point, no sqrt). */
    public static boolean isCollidingSphereBox(double cx, double cy, double cz, double radius,
                                               double minX, double minY, double minZ,
                                               double maxX, double maxY, double maxZ) {
        double nearestX = cx < minX ? minX : (cx > maxX ? maxX : cx);
        double nearestY = cy < minY ? minY : (cy > maxY ? maxY : cy);
        double nearestZ = cz < minZ ? minZ : (cz > maxZ ? maxZ : cz);
        double dx = cx - nearestX;
        double dy = cy - nearestY;
        double dz = cz - nearestZ;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    public static boolean isCollidingEllipsoidBox(Vec3 center, Vec3 scale, AABB box) {
        double nearestX = Mth.clamp((box.minX - center.x) / scale.x, -1, 1) * scale.x + center.x;
        double nearestY = Mth.clamp((box.minY - center.y) / scale.y, -1, 1) * scale.y + center.y;
        double nearestZ = Mth.clamp((box.minZ - center.z) / scale.z, -1, 1) * scale.z + center.z;
        return distanceSquared(center.x, center.y, center.z, nearestX, nearestY, nearestZ) <= 1.0;
    }

    /** Write rotation matrix {@code M = Rz * Rx * Ry} (angles {@code (x, -y, z)}) into out[0..8]. */
    public static void rotationMatrix(float rotX, float rotY, float rotZ, double[] out) {
        float ax = rotX, ay = -rotY, az = rotZ;
        double cosX = Mth.cos(ax), sinX = Mth.sin(ax);
        double cosY = Mth.cos(ay), sinY = Mth.sin(ay);
        double cosZ = Mth.cos(az), sinZ = Mth.sin(az);

        out[0] = cosZ * cosY - sinZ * sinX * sinY;
        out[1] = -sinZ * cosX;
        out[2] = cosZ * sinY + sinZ * sinX * cosY;
        out[3] = sinZ * cosY + cosZ * sinX * sinY;
        out[4] = cosZ * cosX;
        out[5] = sinZ * sinY - cosZ * sinX * cosY;
        out[6] = -cosX * sinY;
        out[7] = sinX;
        out[8] = cosX * cosY;
    }

    public static boolean isCollidingOrientedEllipsoidBox(Vec3 center, Vec3 scale, Vector3f rotationAngles, AABB box) {
        double[] m = new double[9];
        rotationMatrix(rotationAngles.x, rotationAngles.y, rotationAngles.z, m);
        return isCollidingOrientedEllipsoidBox(center.x, center.y, center.z,
                scale.x, scale.y, scale.z, m,
                box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /** Allocation-free oriented ellipsoid vs box (recomputes rotation matrix). */
    public static boolean isCollidingOrientedEllipsoidBox(double cx, double cy, double cz,
                                                          double sx, double sy, double sz,
                                                          float rotX, float rotY, float rotZ,
                                                          double minX, double minY, double minZ,
                                                          double maxX, double maxY, double maxZ) {
        if (sx <= 1.0E-6 || sy <= 1.0E-6 || sz <= 1.0E-6) {
            return false;
        }
        double[] m = new double[9];
        rotationMatrix(rotX, rotY, rotZ, m);
        return isCollidingOrientedEllipsoidBox(cx, cy, cz, sx, sy, sz, m, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** Oriented ellipsoid vs box with a precomputed rotation matrix (block loop reuse). */
    public static boolean isCollidingOrientedEllipsoidBox(double cx, double cy, double cz,
                                                          double sx, double sy, double sz,
                                                          double[] m,
                                                          double minX, double minY, double minZ,
                                                          double maxX, double maxY, double maxZ) {
        double invX = 1.0 / sx, invY = 1.0 / sy, invZ = 1.0 / sz;

        for (int i = 0; i < 8; i++) {
            double px = ((i & 1) == 0 ? minX : maxX) - cx;
            double py = ((i & 2) == 0 ? minY : maxY) - cy;
            double pz = ((i & 4) == 0 ? minZ : maxZ) - cz;
            double lx = px * m[0] + py * m[1] + pz * m[2];
            double ly = px * m[3] + py * m[4] + pz * m[5];
            double lz = px * m[6] + py * m[7] + pz * m[8];
            double nx = lx * invX, ny = ly * invY, nz = lz * invZ;
            if (nx * nx + ny * ny + nz * nz <= 1.0) {
                return true;
            }
        }

        double qx = (cx < minX ? minX : (cx > maxX ? maxX : cx)) - cx;
        double qy = (cy < minY ? minY : (cy > maxY ? maxY : cy)) - cy;
        double qz = (cz < minZ ? minZ : (cz > maxZ ? maxZ : cz)) - cz;
        double lx = qx * m[0] + qy * m[1] + qz * m[2];
        double ly = qx * m[3] + qy * m[4] + qz * m[5];
        double lz = qx * m[6] + qy * m[7] + qz * m[8];
        double nx = lx * invX, ny = ly * invY, nz = lz * invZ;
        return nx * nx + ny * ny + nz * nz <= 1.0;
    }

    // ------------------------------------------------------------------
    // Oriented bounding box (OBB) via the separating axis theorem.
    // ------------------------------------------------------------------

    public static boolean isCollidingOrientedBox(double cx, double cy, double cz,
                                                 double hx, double hy, double hz,
                                                 float rotX, float rotY, float rotZ,
                                                 double minX, double minY, double minZ,
                                                 double maxX, double maxY, double maxZ) {
        double[] m = new double[9];
        rotationMatrix(rotX, rotY, rotZ, m);
        return isCollidingOrientedBox(cx, cy, cz, hx, hy, hz, m, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** OBB vs axis-aligned box with a precomputed rotation matrix (block loop reuse). */
    public static boolean isCollidingOrientedBox(double cx, double cy, double cz,
                                                 double hx, double hy, double hz,
                                                 double[] m,
                                                 double minX, double minY, double minZ,
                                                 double maxX, double maxY, double maxZ) {
        // AABB center / half extents
        double acx = (minX + maxX) * 0.5;
        double acy = (minY + maxY) * 0.5;
        double acz = (minZ + maxZ) * 0.5;
        double ahx = (maxX - minX) * 0.5;
        double ahy = (maxY - minY) * 0.5;
        double ahz = (maxZ - minZ) * 0.5;

        // Translation from OBB center to AABB center
        double tx = acx - cx;
        double ty = acy - cy;
        double tz = acz - cz;

        // OBB world axes = rows of M
        double a1x = m[0], a1y = m[1], a1z = m[2];
        double a2x = m[3], a2y = m[4], a2z = m[5];
        double a3x = m[6], a3y = m[7], a3z = m[8];

        // Face axes of the OBB
        if (separated(a1x, a1y, a1z, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separated(a2x, a2y, a2z, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separated(a3x, a3y, a3z, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;

        // Face axes of the AABB (world axes)
        if (separated(1, 0, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separated(0, 1, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separated(0, 0, 1, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;

        // Edge cross products
        if (separatedCross(a1x, a1y, a1z, 1, 0, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a1x, a1y, a1z, 0, 1, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a1x, a1y, a1z, 0, 0, 1, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a2x, a2y, a2z, 1, 0, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a2x, a2y, a2z, 0, 1, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a2x, a2y, a2z, 0, 0, 1, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a3x, a3y, a3z, 1, 0, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a3x, a3y, a3z, 0, 1, 0, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;
        if (separatedCross(a3x, a3y, a3z, 0, 0, 1, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z)) return false;

        return true;
    }

    /** Test one explicit separating axis. Returns true if the axis separates the boxes. */
    private static boolean separated(double ax, double ay, double az,
                                     double hx, double hy, double hz,
                                     double ahx, double ahy, double ahz,
                                     double tx, double ty, double tz,
                                     double a1x, double a1y, double a1z,
                                     double a2x, double a2y, double a2z,
                                     double a3x, double a3y, double a3z) {
        double ra = hx * Math.abs(ax * a1x + ay * a1y + az * a1z)
                + hy * Math.abs(ax * a2x + ay * a2y + az * a2z)
                + hz * Math.abs(ax * a3x + ay * a3y + az * a3z);
        double rb = ahx * Math.abs(ax) + ahy * Math.abs(ay) + ahz * Math.abs(az);
        double d = Math.abs(ax * tx + ay * ty + az * tz);
        return d > ra + rb + 1.0E-9;
    }

    /** Cross-product separating axis (skips near-zero/degenerate axes). */
    private static boolean separatedCross(double ux, double uy, double uz,
                                          double vx, double vy, double vz,
                                          double hx, double hy, double hz,
                                          double ahx, double ahy, double ahz,
                                          double tx, double ty, double tz,
                                          double a1x, double a1y, double a1z,
                                          double a2x, double a2y, double a2z,
                                          double a3x, double a3y, double a3z) {
        double ax = uy * vz - uz * vy;
        double ay = uz * vx - ux * vz;
        double az = ux * vy - uy * vx;
        double len2 = ax * ax + ay * ay + az * az;
        if (len2 < 1.0E-12) {
            return false;
        }
        return separated(ax, ay, az, hx, hy, hz, ahx, ahy, ahz, tx, ty, tz,
                a1x, a1y, a1z, a2x, a2y, a2z, a3x, a3y, a3z);
    }

    public static Vec3 Matrix3DmultipleVec3(Matrix3d matrix3d, Vec3 vec) {
        double x = vec.x * matrix3d.m00 + vec.y * matrix3d.m01 + vec.z * matrix3d.m02;
        double y = vec.x * matrix3d.m10 + vec.y * matrix3d.m11 + vec.z * matrix3d.m12;
        double z = vec.x * matrix3d.m20 + vec.y * matrix3d.m21 + vec.z * matrix3d.m22;
        return new Vec3(x, y, z);
    }

    private static double distanceSquared(double x1, double y1, double z1,
                                          double x2, double y2, double z2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        double dz = z1 - z2;
        return dx * dx + dy * dy + dz * dz;
    }

    public static Vec3[] getVertices(AABB aabb) {
        return new Vec3[] {
                new Vec3(aabb.minX, aabb.minY, aabb.minZ), new Vec3(aabb.maxX, aabb.minY, aabb.minZ),
                new Vec3(aabb.minX, aabb.maxY, aabb.minZ), new Vec3(aabb.maxX, aabb.maxY, aabb.minZ),
                new Vec3(aabb.minX, aabb.minY, aabb.maxZ), new Vec3(aabb.maxX, aabb.minY, aabb.maxZ),
                new Vec3(aabb.minX, aabb.maxY, aabb.maxZ), new Vec3(aabb.maxX, aabb.maxY, aabb.maxZ)
        };
    }

    public static Vec3 getClosestPoint(AABB aabb, Vec3 center) {
        double closestX = Mth.clamp(center.x, aabb.minX, aabb.maxX);
        double closestY = Mth.clamp(center.y, aabb.minY, aabb.maxY);
        double closestZ = Mth.clamp(center.z, aabb.minZ, aabb.maxZ);
        return new Vec3(closestX, closestY, closestZ);
    }
}
