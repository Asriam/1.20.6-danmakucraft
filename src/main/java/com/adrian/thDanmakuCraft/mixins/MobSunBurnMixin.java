package com.adrian.thDanmakuCraft.mixins;

import com.adrian.thDanmakuCraft.client.compat.IrisCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 開啟 shaderpack（Iris / Oculus）時，把 {@link Mob#isSunBurnTick()} 裡「頭上有沒有方塊」
 * 的判定（{@code Level.canSeeSky(eyePos)}）換成「太陽光線實際照到 bounding box 的 50% 以上」。
 *
 * <p>作法：在 bounding box 內取 3x3x3 個取樣點，沿著太陽方向射線（<b>太陽當下的傾角</b>，
 * 不是直上直下），統計沒被不透光方塊擋住的取樣點；超過 50% 才視為晒到太陽。</p>
 *
 * <p>沒有 shaderpack 時完全走原版邏輯，其餘條件（白天、亮度、不在水/雨中、隨機燃燒機率）
 * 也都保留不動。</p>
 */
@Mixin(Mob.class)
public abstract class MobSunBurnMixin {

    /** 每個軸的取樣點數（3x3x3 = 27 個點）。 */
    @Unique
    private static final int danmakuCraft$SAMPLE_DIV = 3;

    /** 往太陽方向射線的最大長度（格）。 */
    @Unique
    private static final double danmakuCraft$SUN_RAY_LENGTH = 256.0D;

    @Redirect(
            method = "isSunBurnTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;canSeeSky(Lnet/minecraft/core/BlockPos;)Z"
            )
    )
    private boolean danmakuCraft$sunlightCheck(Level level, BlockPos pos) {
        if (!IrisCompat.isShaderPackInUse()) {
            return level.canSeeSky(pos);
        }
        return this.danmakuCraft$isSunlitByRays(level);
    }

    /** bounding box 內超過 50% 的取樣點能直接看到太陽 → true。 */
    @Unique
    private boolean danmakuCraft$isSunlitByRays(Level level) {
        Mob self = (Mob) (Object) this;
        AABB box = self.getBoundingBox();
        Vec3 sunDir = danmakuCraft$sunDirection(level);

        int lit = 0;
        int total = 0;

        for (int ix = 0; ix < danmakuCraft$SAMPLE_DIV; ix++) {
            for (int iy = 0; iy < danmakuCraft$SAMPLE_DIV; iy++) {
                for (int iz = 0; iz < danmakuCraft$SAMPLE_DIV; iz++) {
                    Vec3 sample = new Vec3(
                            Mth.lerp((ix + 0.5D) / danmakuCraft$SAMPLE_DIV, box.minX, box.maxX),
                            Mth.lerp((iy + 0.5D) / danmakuCraft$SAMPLE_DIV, box.minY, box.maxY),
                            Mth.lerp((iz + 0.5D) / danmakuCraft$SAMPLE_DIV, box.minZ, box.maxZ));
                    total++;
                    if (danmakuCraft$rayReachesSun(level, sample, sunDir, self)) {
                        lit++;
                    }
                }
            }
        }

        return lit * 2 >= total;   // >= 50%
    }

    /** 從取樣點往太陽方向射線，途中沒有不透光方塊就回傳 true。 */
    @Unique
    private static boolean danmakuCraft$rayReachesSun(Level level, Vec3 from, Vec3 sunDir, Entity entity) {
        Vec3 start = from;
        Vec3 end = from.add(sunDir.scale(danmakuCraft$SUN_RAY_LENGTH));

        // 遇到透光方塊（玻璃之類，lightBlock == 0）就讓射線穿過去再看下一段
        for (int i = 0; i < 16; i++) {
            BlockHitResult hit = level.clip(new ClipContext(
                    start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            if (hit.getType() == HitResult.Type.MISS) {
                return true;
            }
            BlockPos hitPos = hit.getBlockPos();
            if (level.getBlockState(hitPos).getLightBlock(level, hitPos) > 0) {
                return false;
            }
            start = hit.getLocation().add(sunDir.scale(1.0E-2D));
            if (start.distanceToSqr(from) >= danmakuCraft$SUN_RAY_LENGTH * danmakuCraft$SUN_RAY_LENGTH) {
                return true;
            }
        }
        return true;
    }

    /**
     * 太陽方向（由地面指向太陽，單位向量），與 shaderpack 的太陽／陰影方向對齊。
     *
     * <p>原版的太陽渲染是 {@code Y(-90°) · X(timeOfDay · 360°)} 作用在 (0, 1, 0) 上，
     * Iris 在兩者之間再多一個 {@code Z(sunPathRotation)}。令
     * {@code a = Level.getSunAngle()}、{@code b = sunPathRotation}，展開後就是
     * {@code (-sin a, cos a · cos b, -cos a · sin b)}；沒有 shaderpack 時 b = 0，
     * 退化成原版的 {@code (-sin a, cos a, 0)}。</p>
     */
    @Unique
    private static Vec3 danmakuCraft$sunDirection(Level level) {
        float angle = level.getSunAngle(1.0F);
        float beta = IrisCompat.getSunPathRotation() * Mth.DEG_TO_RAD;
        float sinA = Mth.sin(angle);
        float cosA = Mth.cos(angle);
        return new Vec3(-sinA, cosA * Mth.cos(beta), -cosA * Mth.sin(beta));
    }
}
