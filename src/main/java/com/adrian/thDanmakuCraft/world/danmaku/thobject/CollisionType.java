package com.adrian.thDanmakuCraft.world.danmaku.thobject;

import com.adrian.thDanmakuCraft.util.math.CollisionHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public enum CollisionType {
    AABB(CollisionType::AABB),
    SPHERE(CollisionType::SPHERE),
    ELLIPSOID(CollisionType::Ellipsoid),
    OBB(CollisionType::OBB),
    ;

    private final CollisionFactory factory;

    CollisionType(CollisionFactory factory) {
        this.factory = factory;
    }

    public void collisionEntity(THObject object, Entity entity, Runnable whenColling) {
        if (this.factory.collision(object.getPosition(), object.getSize(), object.getRotation(), entity.getBoundingBox())) {
            whenColling.run();
        }
    }

    public boolean collision(THObject object, AABB aabb) {
        return this.factory.collision(object.getPosition(), object.getSize(), object.getRotation(), aabb);
    }

    public boolean collisionEntity(THObject object, Entity entity) {
        return this.factory.collision(object.getPosition(), object.getSize(), object.getRotation(), entity.getBoundingBox());
    }

    public boolean collisionBlock(THObject object, BlockPos pos) {
        return this.factory.collision(object.getPosition(), object.getSize(), object.getRotation(),
                new AABB(pos.getX(), pos.getY(), pos.getZ(),
                        pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
    }

    /**
     * Allocation-free hit test. Half extents follow each shape's convention:
     * AABB / CUBOID / OBB use size/2, SPHERE uses size.x as radius,
     * ELLIPSOID uses size as the radii.
     */
    public boolean collision(double cx, double cy, double cz,
                             double sx, double sy, double sz,
                             float rx, float ry, float rz,
                             double minX, double minY, double minZ,
                             double maxX, double maxY, double maxZ) {
        return switch (this) {
            case AABB -> CollisionHelper.isCollidingAABB(cx, cy, cz, sx * 0.5, sy * 0.5, sz * 0.5,
                    minX, minY, minZ, maxX, maxY, maxZ);
            case SPHERE -> CollisionHelper.isCollidingSphereBox(cx, cy, cz, sx,
                    minX, minY, minZ, maxX, maxY, maxZ);
            case ELLIPSOID -> CollisionHelper.isCollidingOrientedEllipsoidBox(cx, cy, cz, sx, sy, sz,
                    rx, ry, rz, minX, minY, minZ, maxX, maxY, maxZ);
            case OBB -> CollisionHelper.isCollidingOrientedBox(cx, cy, cz, sx * 0.5, sy * 0.5, sz * 0.5,
                    rx, ry, rz, minX, minY, minZ, maxX, maxY, maxZ);
        };
    }

    public static boolean AABB(Vec3 center, Vec3 size, Vector3f rotation, AABB aabb) {
        return CollisionHelper.isCollidingAABB(center, size, aabb);
    }

    public static boolean SPHERE(Vec3 center, Vec3 scale, Vector3f rotation, AABB aabb) {
        return CollisionHelper.isCollidingSphereBox(center, scale.x, aabb);
    }

    public static boolean Ellipsoid(Vec3 center, Vec3 scale, Vector3f rotation, AABB aabb) {
        return CollisionHelper.isCollidingOrientedEllipsoidBox(center, scale, rotation, aabb);
    }

    public static boolean OBB(Vec3 center, Vec3 size, Vector3f rotation, AABB aabb) {
        return CollisionHelper.isCollidingOrientedBox(center.x, center.y, center.z,
                size.x * 0.5, size.y * 0.5, size.z * 0.5,
                rotation.x, rotation.y, rotation.z,
                aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
    }

    public interface CollisionFactory {
        boolean collision(Vec3 center, Vec3 scale, Vector3f rotation, AABB aabb);
    }
}
