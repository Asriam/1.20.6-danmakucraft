package com.adrian.thDanmakuCraft.client.renderer.entity.mount;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.client.renderer.raycasting.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.Objects;

/**
 * 掃帚坐騎的蓄力 / 衝刺特效。
 *
 * <p>全部由程式生成幾何（法陣環、上升環、被吸進來的火花、中心光暈、釋放衝擊波），
 * 只用到三張白色貼圖，顏色在頂點上染。加法混合，所以看起來會發光。</p>
 *
 * <p>座標系：{@code BroomMountRenderer.render} 進入時的 PoseStack 已經平移到實體位置、
 * 且沒有旋轉，所以這裡的 +Y 就是世界向上。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class BroomMountChargeFX {

    private BroomMountChargeFX() {
    }

    private static final ResourceLocation GLOW =
            ResourceLocationUtil.thdanmakucraft("textures/entity/mount/charge_glow.png");
    private static final ResourceLocation STREAK =
            ResourceLocationUtil.thdanmakucraft("textures/entity/mount/charge_streak.png");
    private static final ResourceLocation RING =
            ResourceLocationUtil.thdanmakucraft("textures/entity/mount/charge_ring.png");

    // 貼圖一律走 eyes：加法混合 + 只寫顏色 + 全亮度，正好是發光 billboard 要的
    private static final RenderType GLOW_TYPE = RenderType.eyes(GLOW);
    private static final RenderType STREAK_TYPE = RenderType.eyes(STREAK);
    private static final RenderType RING_TYPE = RenderType.eyes(RING);

    private static final int FULL_BRIGHT = 0xF000F0;

    public static final LegacyBufferBuilder BROOM_EFFECT_BUFFER_1 = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder BROOM_EFFECT_BUFFER_2 = new LegacyBufferBuilder(4096);

    public static void render(PoseStack poseStack, MultiBufferSource buffers, EntityRenderDispatcher dispatcher,
                             BroomMount broom, float partialTick) {
        float time = broom.tickCount + partialTick;
        float charge = broom.getChargeProgress(partialTick);
        //float boostT = broom.isBoosting() ? broom.getBoostProgress(partialTick) : 0.0F;
        //float kick = broom.isBoosting() ? (1.0F - boostT) : 0.0F;
        float kick = Math.clamp((float) (broom.getDeltaMovement().length()-2.0f)/6.0f,0.0f,1.0f);
        float powKick = (float) Math.pow(kick,0.6f);
        //float power = broom.getBoostCharge();

        if (charge < 0.01F && kick <= 0.005F) {
            return;
        }
        //powKick = 1.0f;
        float pulse = 1.0F + 0.1F * powKick * Mth.sin(time * 0.55F);
        float pulse2 = 1.0F + 0.02F * charge * Mth.sin(time* 2.0f);

        boolean isThirdPerson = Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON;
        if (!(isThirdPerson && Objects.equals(broom.getControllingPassenger(), Minecraft.getInstance().player)) ) {
        Vector3f rotation = broom.getRotation(partialTick);
        Vector3f offsetRotation = new Vector3f(rotation.x, rotation.y, rotation.z);
        float aaa = (float) Math.pow(1.0f-kick,1.2f);
        Vector3f scale = new Vector3f(3.0f+ 2.0f*aaa,3.0f + 2.0f * aaa, 4.0f + 6.0f* aaa).mul(pulse);
        LivingEntity passenger = broom.getControllingPassenger();
        Vec3 pos1 = passenger == null ? broom.getPosition(partialTick) : passenger.getPosition(partialTick);
        Vector3f center = pos1.subtract(Minecraft.getInstance().getEntityRenderDispatcher().camera.getPosition()).toVector3f()
                .add(0.0f,1.0f,0.0f);

        Color color = new Color(255,160,0,200).multiply(0.9f*powKick);
        Color color2 = new Color(0,255,100,200).multiply(0.8f*powKick);
        Color coreColor = new Color(255,255,255,255).multiply(0.8f);

        Matrix4f matrix4f = new Matrix4f();
        //matrix4f.scale(scale.x, scale.y, scale.z);
        matrix4f.rotateYXZ(offsetRotation.y,offsetRotation.x,offsetRotation.z);
        BROOM_EFFECT_BUFFER_1.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_1),
                center.add(new Vector3f(0.0f,0.16f,0.0f).add(matrix4f.transformPosition(new Vector3f(0.0f, -0.7f, 0.86f))),new Vector3f()),
                offsetRotation.add(Mth.PI * 0.5f,0.0f,0.0f, new Vector3f()),
                new Vector3f(0.6f,0.8f,0.6f).mul(charge*pulse2),
                new Color(255,160,0,200).multiply(charge*0.9f),
                coreColor.multiply(charge*0.7f),
                new Vector4f(0.4f, 2.0f,  -0.3f, 1.0f),
                RayCastingHelper.Shape.Ellipsoid);
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_1),
                center.add(new Vector3f(0.0f,0.16f,0.0f).add(matrix4f.transformPosition(new Vector3f(0.0f, -0.7f, 0.86f))),new Vector3f()),
                offsetRotation,
                new Vector3f(6.0f).mul(1.0f - charge),
                new Color(255,160,0,200).multiply(charge*0.8f),
                new Color(0,0,0,0),
                new Vector4f(0.2f, 2.0f,  -0.2f, 2.0f),
                RayCastingHelper.Shape.Ellipsoid);
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_1),
                center.add(matrix4f.transformPosition(new Vector3f(0.0f, 0.0f, 2.0f)), new Vector3f()),
                offsetRotation,
                scale.mul(new Vector3f(0.8f,0.8f,0.9f), new Vector3f()),
                color2,
                new Color(0,0,0,0),
                new Vector4f(0.4f, 2.0f,  -0.2f, 2.0f),
                RayCastingHelper.Shape.ArrowOutLayer2);
        BROOM_EFFECT_BUFFER_2.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
        RayCastingHelper.renderShape(
                    new VertexBuilder(BROOM_EFFECT_BUFFER_2),
                    center.add(new Vector3f(0.0f,0.16f,0.0f).add(matrix4f.transformPosition(new Vector3f(0.0f, -0.7f, 2.4f))),new Vector3f()),
                    offsetRotation.add(Mth.PI * 0.5f,0.0f,0.0f, new Vector3f()),
                    new Vector3f(0.8f,2.0f*kick,0.8f),
                    new Color(255,160,0,200).multiply(kick*0.8f),
                    coreColor.multiply(kick*0.8f),
                    new Vector4f(0.4f, 2.0f,  -0.3f, 1.0f),
                    RayCastingHelper.Shape.Flame);
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_2),
                center.add(matrix4f.transformPosition(new Vector3f(0.0f, 0.0f, 2.0f))),
                offsetRotation,
                scale,
                color,
                new Color(0,0,0,0),
                new Vector4f(0.26f, 1.0f,  -0.2f, 2.0f),
                RayCastingHelper.Shape.ArrowOutLayer);

        MyRenderTargets.BROOM_EFFECT_TARGET.bindWrite(true);
        RenderTypes.TEST_ELLIPSOID.setupRenderState();
        RenderUtil.drawAndClose(BROOM_EFFECT_BUFFER_2.end());
        RenderUtil.drawAndClose(BROOM_EFFECT_BUFFER_1.end());
        RenderTypes.TEST_ELLIPSOID.clearRenderState();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    // ------------------------------------------------------------------ 地面法陣

    private static void renderSigil(PoseStack.Pose pose, MultiBufferSource buffers, float time, float charge, float breathe) {
        VertexConsumer vc = buffers.getBuffer(RING_TYPE);
        float beat = 0.35F + 0.65F * breathe;

        float outerRadius = 1.45F + 1.85F * charge;
        float alpha = charge * (0.32F + 0.14F * breathe);
        horizontalRing(vc, pose, 0.05F, outerRadius, time * 0.055F,
                hot(charge, (int) (alpha * 255.0F)));

        // 反向旋轉的內圈
        horizontalRing(vc, pose, 0.06F, outerRadius * 0.58F, -time * 0.085F,
                argb(255, 118, 196, (int) (alpha * 150.0F)));

        // 滿蓄力時中心再亮一圈
        if (charge > 0.985F) {
            horizontalRing(vc, pose, 0.07F, (0.85F + 0.12F * beat) * (1.0F + 0.1F * breathe), time * 0.14F,
                    argb(255, 250, 235, (int) (200.0F * beat)));
        }
    }

    private static void renderRisingRings(PoseStack.Pose pose, MultiBufferSource buffers, float time, float charge) {
        VertexConsumer vc = buffers.getBuffer(RING_TYPE);
        for (int i = 0; i < 3; i++) {
            float phase = (time * 0.021F + i / 3.0F) % 1.0F;
            float y = 0.08F + phase * 2.15F;
            float radius = Mth.lerp(phase, 2.35F, 1.0F) * (0.6F + 0.4F * charge);
            float alpha = (1.0F - phase) * 0.38F * charge;
            if (alpha <= 0.01F) {
                continue;
            }
            horizontalRing(vc, pose, y, radius, time * (0.09F + 0.03F * i),
                    hot(charge, (int) (alpha * 255.0F)));
        }
    }

    // ------------------------------------------------------------------ 被吸進來的火花

    private static void renderSparks(PoseStack.Pose pose, MultiBufferSource buffers, float time, float charge,
                                     Vector3f right, Vector3f up, Vector3f normal) {
        VertexConsumer vc = buffers.getBuffer(STREAK_TYPE);
        int count = 10 + (int) (30.0F * charge);
        for (int i = 0; i < count; i++) {
            float seed = hash(i * 31 + 7);
            float phase = (time * (0.032F + 0.05F * seed) + seed * 3.7F) % 1.0F;
            float radius = Mth.lerp(phase, 2.55F, 0.45F);
            float angle = time * (0.09F + 0.22F * charge) + seed * Mth.TWO_PI + phase * 3.0F;

            float x = Mth.cos(angle) * radius;
            float z = Mth.sin(angle) * radius;
            float y = 0.25F + hash(i * 17 + 3) * 1.35F + phase * 0.2F;

            // 朝中心（略往上）飛
            Vector3f dir = new Vector3f(-x, 0.18F + 0.25F * charge, -z).normalize();
            Vector3f tangent = new Vector3f(dir).sub(new Vector3f(normal).mul(dir.dot(normal)));
            if (tangent.lengthSquared() < 1.0E-5F) {
                continue;
            }
            tangent.normalize();
            Vector3f side = new Vector3f(normal).cross(tangent).normalize();

            float halfLength = (0.16F + 0.34F * charge) * (0.6F + 0.8F * seed);
            float halfWidth = 0.035F + 0.03F * charge;
            float alpha = (0.20F + 0.35F * charge) * (1.0F - phase * 0.6F);
            int color = hot(charge, (int) (alpha * 255.0F));

            streak(vc, pose, x, y, z, tangent, side, halfLength, halfWidth, color);
        }
    }

    // ------------------------------------------------------------------ 掃帚本體的光暈

    private static void renderAura(PoseStack.Pose pose, MultiBufferSource buffers, float time, float charge,
                                   Vector3f right, Vector3f up) {
        VertexConsumer vc = buffers.getBuffer(GLOW_TYPE);
        float breathe = 0.5F + 0.5F * Mth.sin(time * 0.5F);

        float inner = (0.08F + 0.34F * charge) * (0.88F + 0.12F * breathe);
        billboard(vc, pose, right, up, 0.0D, 0.82D, 0.0D,
                0.55F + 0.55F * charge, 0.55F + 0.55F * charge,
                hot(charge, (int) (inner * 255.0F)));

        float outer = (0.03F + 0.16F * charge) * (0.8F + 0.2F * breathe);
        billboard(vc, pose, right, up, 0.0D, 0.82D, 0.0D,
                1.05F + 1.25F * charge, 0.85F + 1.05F * charge,
                argb(255, 116, 196, (int) (outer * 255.0F)));
    }

    // ------------------------------------------------------------------ 釋放衝擊波

    private static void renderBurst(PoseStack.Pose pose, MultiBufferSource buffers, float time, float kick,
                                    float power, Vector3f right, Vector3f up, Vector3f normal) {
        float t = 1.0F - kick;
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float radius = 0.6F + (4.0F + 5.5F * power) * ease;
        int alpha = (int) (185.0F * kick);

        horizontalRing(buffers.getBuffer(RING_TYPE), pose, 0.06F, radius, time * 0.02F,
                argb(255, 252, 236, alpha));
        horizontalRing(buffers.getBuffer(RING_TYPE), pose, 0.10F, radius * 0.72F, -time * 0.03F,
                argb(255, 150, 210, (int) (alpha * 0.65F)));

        VertexConsumer glow = buffers.getBuffer(GLOW_TYPE);
        billboard(glow, pose, right, up, 0.0D, 0.85D, 0.0D,
                1.2F + 2.6F * ease, 1.0F + 2.2F * ease,
                argb(255, 255, 246, (int) (alpha * 0.8F)));

        VertexConsumer vc = buffers.getBuffer(STREAK_TYPE);
        int rays = 20;
        for (int i = 0; i < rays; i++) {
            float seed = hash(i * 13 + 5);
            float angle = seed * Mth.TWO_PI + i * 0.7F;
            float spread = 0.35F + 0.9F * hash(i * 7 + 1);
            float length = (1.1F + 2.6F * power) * ease * (0.6F + 0.8F * spread);
            if (length < 0.05F) {
                continue;
            }
            float sx = Mth.cos(angle) * radius * 0.9F;
            float sz = Mth.sin(angle) * radius * 0.9F;
            float sy = 0.55F + (hash(i * 3 + 2) - 0.5F) * 1.1F;

            Vector3f dir = new Vector3f(sx, sy - 0.85F, sz).normalize();
            Vector3f tangent = new Vector3f(dir).sub(new Vector3f(normal).mul(dir.dot(normal)));
            if (tangent.lengthSquared() < 1.0E-5F) {
                continue;
            }
            tangent.normalize();
            Vector3f side = new Vector3f(normal).cross(tangent).normalize();
            streak(vc, pose, sx, sy, sz, tangent, side, length * 0.5F, 0.03F + 0.02F,
                    argb(255, 255, 240, (int) (alpha * 0.85F)));
        }
    }

    // ------------------------------------------------------------------ 幾何

    /** 水平（XZ 平面）貼圖圓環。 */
    private static void horizontalRing(VertexConsumer vc, PoseStack.Pose pose, float y, float radius, float rotation,
                                       int color) {
        float cos = Mth.cos(rotation);
        float sin = Mth.sin(rotation);
        Vector3f axisU = new Vector3f(cos, 0.0F, sin).mul(radius);
        Vector3f axisV = new Vector3f(-sin, 0.0F, cos).mul(radius);
        Vector3f center = new Vector3f(0.0F, y, 0.0F);

        Vector3f p0 = new Vector3f(center).sub(axisU).sub(axisV);
        Vector3f p1 = new Vector3f(center).add(axisU).sub(axisV);
        Vector3f p2 = new Vector3f(center).add(axisU).add(axisV);
        Vector3f p3 = new Vector3f(center).sub(axisU).add(axisV);
        texQuad(vc, pose, color, p0, p1, p2, p3, 0.0F, 1.0F, 1.0F, 0.0F);
    }

    /** 面向相機的貼圖方塊。 */
    private static void billboard(VertexConsumer vc, PoseStack.Pose pose, Vector3f right, Vector3f up,
                                  double x, double y, double z, float halfWidth, float halfHeight, int color) {
        Vector3f r = new Vector3f(right).mul(halfWidth);
        Vector3f u = new Vector3f(up).mul(halfHeight);
        Vector3f c = new Vector3f((float) x, (float) y, (float) z);

        Vector3f p0 = new Vector3f(c).sub(r).sub(u);
        Vector3f p1 = new Vector3f(c).add(r).sub(u);
        Vector3f p2 = new Vector3f(c).add(r).add(u);
        Vector3f p3 = new Vector3f(c).sub(r).add(u);
        texQuad(vc, pose, color, p0, p1, p2, p3, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    /** 沿 tangent 拉長的貼圖條（速度線／火花）。 */
    private static void streak(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z,
                               Vector3f tangent, Vector3f side, float halfLength, float halfWidth, int color) {
        Vector3f t = new Vector3f(tangent).mul(halfLength);
        Vector3f s = new Vector3f(side).mul(halfWidth);
        Vector3f c = new Vector3f(x, y, z);

        Vector3f p0 = new Vector3f(c).sub(t).sub(s);
        Vector3f p1 = new Vector3f(c).add(t).sub(s);
        Vector3f p2 = new Vector3f(c).add(t).add(s);
        Vector3f p3 = new Vector3f(c).sub(t).add(s);
        texQuad(vc, pose, color, p0, p1, p2, p3, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    /** 貼圖四邊形，兩面都送（RenderType 有背面剔除）。 */
    private static void texQuad(VertexConsumer vc, PoseStack.Pose pose, int color,
                                Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                                float u0, float v0, float u1, float v1) {
        texVertex(vc, pose, a, color, u0, v0);
        texVertex(vc, pose, b, color, u1, v0);
        texVertex(vc, pose, c, color, u1, v1);
        texVertex(vc, pose, d, color, u0, v1);

        texVertex(vc, pose, d, color, u0, v1);
        texVertex(vc, pose, c, color, u1, v1);
        texVertex(vc, pose, b, color, u1, v0);
        texVertex(vc, pose, a, color, u0, v0);
    }

    private static void texVertex(VertexConsumer vc, PoseStack.Pose pose, Vector3f p, int color, float u, float v) {
        vc.addVertex(pose, p.x, p.y, p.z)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(0.0F, 1.0F, 0.0F);
    }

    // ------------------------------------------------------------------ 顏色 / 雜訊

    /** 金 → 白熱。{@code t} = 蓄力程度。 */
    private static int hot(float t, int alpha) {
        float c = Mth.clamp(t, 0.0F, 1.0F);
        int r = 255;
        int g = (int) Mth.lerp(c, 186.0F, 250.0F);
        int b = (int) Mth.lerp(c, 70.0F, 235.0F);
        return argb(r, g, b, alpha);
    }

    private static int argb(int r, int g, int b, int a) {
        return (Mth.clamp(a, 0, 255) << 24)
                | (Mth.clamp(r, 0, 255) << 16)
                | (Mth.clamp(g, 0, 255) << 8)
                | Mth.clamp(b, 0, 255);
    }

    private static float hash(int i) {
        float x = Mth.sin(i * 12.9898F + 78.233F) * 43758.5453F;
        return x - Mth.floor(x);
    }
}
