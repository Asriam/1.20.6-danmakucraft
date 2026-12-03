package com.adrian.thDanmakuCraft.client.renderer.entity.mount;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.client.renderer.raycasting.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.Blend;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.checkerframework.checker.units.qual.C;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 掃帚坐騎的特效（蓄力光球、衝刺火焰、流線）。
 *
 * <h2>對齊方式</h2>
 * 所有錨點都寫在<b>模型座標</b>：原點 = 實體腳底，1 單位 = 1 格，+Y 向上，
 * +Z 是鬃毛那一端（騎士前方是 -Z）。{@link #modelRotation} + {@link #toCameraSpace}
 * 會套用跟 {@link BroomMountRenderer} <b>完全相同</b>的矩陣：
 * <pre>
 *   繞樞軸 (0, 1.5, 0) 做 rotateYXZ(視角) → rotateX(蓄力傾角) → 平移回樞軸
 * </pre>
 * 所以模型怎麼轉、怎麼後仰，特效就跟著轉，不需要再手動猜偏移。
 *
 * <p>要加新特效時，只要挑一個模型座標的錨點（見下面的 {@code BRISTLE_*} 常數）
 * 丟給 {@link #toCameraSpace} 就好。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class BroomMountChargeFX {

    private BroomMountChargeFX() {
    }

    /** 模型旋轉樞軸的高度：{@code BroomMountModel} 的 main 在 y = 24/16。 */
    private static final float PIVOT_Y = 1.5F;

    // ---- 模型座標錨點（掃帚模型實際幾何，不是猜的） ----
    /** 鬃毛團中心：bone3 扇形（z 0.1~0.6）與 bone22 扇形（z 0.44~1.75）的中段。 */
    private static final Vector3f BRISTLE_CORE = new Vector3f(0.0F, 0.7F, 0.95F);
    /** 鬃毛尾端：bone22 鬃毛最遠到 z ≈ 1.75。 */
    private static final Vector3f BRISTLE_TIP = new Vector3f(0.0F, 0.80F, 1.80F);
    /** 火焰中心：尾端再往後一點，火焰往後拖。 */
    private static final Vector3f PLUME_CENTER = new Vector3f(0.0F, 0.80F, 5.0F);

    public static final LegacyBufferBuilder BROOM_EFFECT_BUFFER_1 = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder BROOM_EFFECT_BUFFER_2 = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder BROOM_RING_BUFFER = new LegacyBufferBuilder(4096);
    // 原本寫 charge_rings.png，但資源裡只有 charge_ring.png，先用這張
    private static final ResourceLocation CHARGE_RING_TEXTURE = ResourceLocationUtil.thdanmakucraft("textures/entity/mount/charge_ring.png");
    private static final ResourceLocation CHARGE_RING_STREAK_TEXTURE = ResourceLocationUtil.thdanmakucraft("textures/spellcard/eff_line.png");

    public static void render(PoseStack poseStack, MultiBufferSource buffers, EntityRenderDispatcher dispatcher,
                             BroomMount broom, float partialTick) {

        float time = broom.tickCount + partialTick;
        float charge = broom.getSyncedChargeProgress(partialTick);
        float kick = Mth.clamp((float) (broom.getDeltaMovement().length() - 2.0F) / 4.0F * 1.2f, 0.0F, 1.0F);
        float powKick = (float) Math.pow(kick, 0.6F);

        if (charge < 0.01F && kick <= 0.005F) {
            return;
        }

        //kick = 1.0f;
        float pulse = 1.0F + 0.1F * powKick * Mth.sin(time * 0.55F);
        float pulse2 = 1.0F + 0.02F * charge * Mth.sin(time * 2.0F);
        float aaa = (float) Math.pow(1.0F - kick, 1.2F);

        renderChargeRing(buffers,dispatcher,broom,partialTick);

        // 第一人稱（自己騎）不畫：這個 target 是整個螢幕大小，貼在相機上會直接糊滿畫面
        Minecraft minecraft = Minecraft.getInstance();
        if (Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON
                && broom.getControllingPassenger() == minecraft.player) {
            return;
        }

        // ---- 對齊：用模型的矩陣把錨點轉到相機相對座標 ----
        Matrix4f modelRotation = modelRotation(broom, partialTick);
        Vector3f core = toCameraSpace(dispatcher, broom, partialTick, modelRotation, new Vector3f(0.0F, 0.6F, 1.6F));
        Vector3f tip = toCameraSpace(dispatcher, broom, partialTick, modelRotation, new Vector3f(0.0F, 0.80F, 1.80F));

        // 形狀的朝向：shader 內部是 Rz*Ry*Rx，模型是 Ry*Rx*Rz，
        // 所以把模型矩陣重新分解成 shader 的 Euler，滾轉（壓彎）才不會歪。
        Vector3f baseRotation = toShaderEuler(modelRotation);
        Vector3f flameRotation = toShaderEuler(new Matrix4f(modelRotation).rotateX(Mth.PI * 0.5F));
        Color color = new Color(255, 160, 0, 200).multiply(0.9F * powKick);
        Color color2 = new Color(0, 255, 100, 200).multiply(0.8F * powKick);
        Color coreColor = new Color(255, 255, 255, 255).multiply(0.8F);
        Vector3f scale = new Vector3f(3.0F + 2.0F * aaa, 3.0F + 2.0F * aaa, 4.0F + 6.0F * aaa).mul(pulse);

        BROOM_EFFECT_BUFFER_1.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
        // 1. 鬃毛中心的蓄力光球
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_1),
                new Vector3f(core),
                flameRotation,
                new Vector3f(0.6F, 0.8F, 0.6F).mul(charge * pulse2),
                new Color(255, 160, 0, 200).multiply(charge * 0.9F),
                coreColor.multiply(charge * 0.7F),
                new Vector4f(0.4F, 2.0F, -0.3F, 1.0F),
                RayCastingHelper.Shape.Ellipsoid);
        // 2. 包住整支掃帚的蓄力光暈（越蓄越小）
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_1),
                new Vector3f(core),
                baseRotation,
                new Vector3f(6.0F).mul(1.0F - charge),
                new Color(255, 160, 0, 200).multiply(charge * 0.8F),
                new Color(0, 0, 0, 0),
                new Vector4f(0.6F, 1.0F, 0.2F, 2.0F),
                RayCastingHelper.Shape.Ellipsoid);
        // 3. 尾端流線（沿掃帚軸向後）
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_1),
                new Vector3f(tip),
                baseRotation,
                scale.mul(new Vector3f(0.8F, 0.8F, 0.9F), new Vector3f()),
                color2,
                new Color(0, 0, 0, 0),
                new Vector4f(0.4F, 2.0F, -0.2F, 2.0F),
                RayCastingHelper.Shape.ArrowOutLayer2);

        //kick = 1.0f;
        BROOM_EFFECT_BUFFER_2.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
        //BROOM_EFFECT_BUFFER_3.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
        if(kick > 0.1f) {
            Vector3f flameScale = new Vector3f(0.8F, 6.0F * kick, 0.8F);
            Vector3f plume = toCameraSpace(dispatcher, broom, partialTick, modelRotation, new Vector3f(0.0F, 0.6F, 2.4F).add(0.0f,0.0f, flameScale.y*0.5f));
            // 4. 體積火焰：貼在鬃毛尾端往後燒
            RayCastingHelper.renderShape(
                    new VertexBuilder(BROOM_EFFECT_BUFFER_2),
                    new Vector3f(plume),
                    flameRotation,
                    flameScale,
                    new Color(255, 160, 0, 200).multiply(kick * 0.9F),
                    coreColor.multiply(kick * 0.9F),
                    new Vector4f(0.4F, 2.0F, -0.3F, 1.0F),
                    RayCastingHelper.Shape.Flame);
            // 5. 第二層流線
            RayCastingHelper.renderShape(
                    new VertexBuilder(BROOM_EFFECT_BUFFER_2),
                    new Vector3f(tip),
                    baseRotation,
                    scale,
                    color,
                    new Color(0, 0, 0, 0),
                    new Vector4f(0.26F, 1.0F, -0.2F, 2.0F),
                    RayCastingHelper.Shape.ArrowOutLayer);
            // 6. 包住整支掃帚的釋放光暈
            /*RayCastingHelper.renderShape(
                    new VertexBuilder(BROOM_EFFECT_BUFFER_3),
                    new Vector3f(core),
                    baseRotation,
                    new Vector3f(6.0F).mul(1.0F - kick),
                    new Color(255, 160, 0, 200).multiply(kick * 0.8F),
                    new Color(0, 0, 0, 0),
                    new Vector4f(0.2F, 2.0F, -0.2F, 2.0F),
                    RayCastingHelper.Shape.Ellipsoid);*/
        }
        RenderTypes.TEST_ELLIPSOID.setupRenderState();
        //RenderUtil.drawAndClose(BROOM_EFFECT_BUFFER_3.end());
        RenderSystem.depthMask(false);
        MyRenderTargets.BROOM_EFFECT_TARGET.bindWrite(true);
        RenderUtil.drawAndClose(BROOM_EFFECT_BUFFER_2.end());
        RenderSystem.depthMask(true);
        RenderUtil.drawAndClose(BROOM_EFFECT_BUFFER_1.end());
        RenderTypes.TEST_ELLIPSOID.clearRenderState();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    public static void renderChargeRing(MultiBufferSource buffers, EntityRenderDispatcher dispatcher,
                                        BroomMount broom, float partialTick){
        float boostT = broom.isBoosting() ? broom.getBoostProgress(partialTick) : 0.0F;
        float release = broom.isBoosting() ? (1.0F - boostT) : 0.0F;
        float charge = broom.getSyncedChargeProgress(partialTick);
        if (charge <= 0.01F) {
            return;
        }

        float time = broom.tickCount + partialTick;
        Matrix4f rotation = modelRotation(broom, partialTick);

        // 環躺在模型的 XY 平面上（垂直於掃帚軸），所以正面永遠朝向相機
        Vector3f right = rotation.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F));
        Vector3f up = rotation.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
        Vector3f forward = rotation.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F));

        float spin = (float) (time * (0.2F + 0.05F * Math.pow(1.0f - charge,3.0f)));
        float pulse = charge >= 0.985F ? 1.0F + 0.05F * Mth.sin(time * 0.9F) : 1.0F;
        float radius = (0.75F) * pulse;

        RenderType renderType = RenderTypes.RENDER_TYPE_BROOM_RING.apply(
                new RenderTypes.RENDER_TYPE_2D_DANMAKU_CONTEXT(CHARGE_RING_TEXTURE, THBlendMode.getBlendMode(Blend.add))
        );
        MyRenderTargets.BROOM_RING_TARGET.bindWrite(true);
        BROOM_RING_BUFFER.begin(renderType.mode(),renderType.format());
        VertexBuilder builder = new VertexBuilder(BROOM_RING_BUFFER);
        // 頂點座標已經是「相機相對世界座標」，所以用單位矩陣

        float charge2 = (float) Math.pow(Math.min(charge * 2.0f,1.0f),0.2f);
        // 底環：整圈淡淡的，越蓄越亮
        float finalRadius = radius + 6.0f *(1.0f - charge2);
        Vector3f center = toCameraSpace(dispatcher, broom, partialTick, rotation, new Vector3f(0.0F, 0.7F, 1.2F));
        Vector3f center2 = toCameraSpace(dispatcher, broom, partialTick, rotation, new Vector3f(0.0F, 0.7F, 1.23F));
        ringQuad(builder, center, right, up, finalRadius, spin,
                new Color(250, 255, 120, (int) (255.0F * charge)));

        ringQuad(builder, center2, right, up, finalRadius * 0.78f, -spin,
                new Color(250, 255, 120, (int) (255.0F * charge)));
        renderType.setupRenderState();
        RenderUtil.drawAndClose(BROOM_RING_BUFFER.end());
        BROOM_RING_BUFFER.begin(renderType.mode(),renderType.format());
        float streakSpin = time * (0.25F + 0.15F * charge);
        for (int i = 0; i < 3; i++) {
            Vector3f center3 = toCameraSpace(dispatcher, broom, partialTick, rotation, new Vector3f(0.0F, 0.7F, 1.4f + i * 0.26f));
            float streakRadius = finalRadius * (0.66F + 0.16F * i);
            float streakWidth = 0.8f;
            float layerSpin = streakSpin * (i % 2 == 0 ? 1.0F : -1.0F) * (1.0F + 0.35F * i);
            ringStreak(builder, center3, right, up, forward, streakWidth, streakRadius, layerSpin,
                    new Color(255, 255, 20, Math.max(0, (int) (180.0f * Math.pow(charge,2.0f + i)))));
        }
        RenderSystem.setShaderTexture(0, CHARGE_RING_STREAK_TEXTURE);
        RenderUtil.drawAndClose(BROOM_RING_BUFFER.end());
    }

    /** 整圈貼圖（繞著環心轉 {@code spin}）。兩面都送，避免被背面剔除。 */
    private static void ringQuad(VertexBuilder builder, Vector3f center,
                                 Vector3f right, Vector3f up,float radius, float spin, Color color) {
        float cos = Mth.cos(spin);
        float sin = Mth.sin(spin);
        Vector3f r = new Vector3f(right).mul(radius);
        Vector3f u = new Vector3f(up).mul(radius);

        Vector3f rr = new Vector3f(r).mul(cos).add(new Vector3f(u).mul(sin));
        Vector3f uu = new Vector3f(u).mul(cos).sub(new Vector3f(r).mul(sin));

        Vector3f p0 = new Vector3f(center).sub(rr).sub(uu);
        Vector3f p1 = new Vector3f(center).add(rr).sub(uu);
        Vector3f p2 = new Vector3f(center).add(rr).add(uu);
        Vector3f p3 = new Vector3f(center).sub(rr).add(uu);

        ringVertex(builder, p0, 0.0F, 1.0F, color);
        ringVertex(builder, p1, 1.0F, 1.0F, color);
        ringVertex(builder, p2, 1.0F, 0.0F, color);
        ringVertex(builder, p3, 0.0F, 0.0F, color);

        ringVertex(builder, p3, 0.0F, 0.0F, color);
        ringVertex(builder, p2, 1.0F, 0.0F, color);
        ringVertex(builder, p1, 1.0F, 1.0F, color);
        ringVertex(builder, p0, 0.0F, 1.0F, color);
    }

    /**
     * 一圈有寬度的 streak 環（沿著圓周鋪貼圖）。
     *
     * <p>作法參考 {@code EntityTHSpellCardRenderer} 的 aura 環：把圓周切成 {@code edges} 段，
     * 每段用「內圈兩點 + 外圈兩點」圍成一個四邊形；U 沿著圓周重複 {@code repeats} 次，
     * V 跨過環的寬度，所以貼圖的長軸會繞著圓跑。</p>
     *
     * @param width  環的徑向寬度（格）
     * @param radius 環的半徑（格）
     * @param spin   繞著環心的旋轉角（弧度）
     */
    private static void ringStreak(VertexBuilder builder, Vector3f center,
                                   Vector3f right, Vector3f up, Vector3f forward,
                                   float width, float radius, float spin, Color color) {
        int edges = 12;
        int repeats = 1;
        float step = Mth.TWO_PI / edges;

        for (int i = 0; i < edges; i++) {
            float a0 = i * step + spin;
            float a1 = (i + 1) * step + spin;

            Vector3f d0 = new Vector3f(right).mul(Mth.cos(a0)).add(new Vector3f(up).mul(Mth.sin(a0)));
            Vector3f d1 = new Vector3f(right).mul(Mth.cos(a1)).add(new Vector3f(up).mul(Mth.sin(a1)));

            Vector3f p0 = new Vector3f(center).add(new Vector3f(d0).add(new Vector3f(forward).mul(-width*0.5f)).mul(radius));
            Vector3f p1 = new Vector3f(center).add(new Vector3f(d1).add(new Vector3f(forward).mul(-width*0.5f)).mul(radius));
            Vector3f p2 = new Vector3f(center).add(new Vector3f(d1).add(new Vector3f(forward).mul(width*0.5f)).mul(radius));
            Vector3f p3 = new Vector3f(center).add(new Vector3f(d0).add(new Vector3f(forward).mul(width*0.5f)).mul(radius));

            float u0 = (float) i / edges * repeats;
            float u1 = (float) (i + 1) / edges * repeats;

            float uOffset = 1.0F/8.0f * 2.0f;
            ringVertex(builder, p0,uOffset + 0.0F, u0, color);
            ringVertex(builder, p1,uOffset + 0.0F, u1, color);
            ringVertex(builder, p2,uOffset + 1.0F/8.0f, u1, color);
            ringVertex(builder, p3,uOffset + 1.0F/8.0f, u0, color);

            // 背面也送：RenderType 有背面剔除
            ringVertex(builder, p3, uOffset+1.0F/8.0f, u0, color);
            ringVertex(builder, p2, uOffset+1.0F/8.0f, u1, color);
            ringVertex(builder, p1, uOffset+0.0F, u1, color);
            ringVertex(builder, p0, uOffset+0.0F, u0, color);
        }
    }

    private static void ringVertex(VertexBuilder builder, Vector3f point,
                                   float u, float v, Color color) {
        builder.vertex(point.x, point.y, point.z).uv(u, v).color(color).endVertex();
                //.setOverlay(OverlayTexture.NO_OVERLAY)
                //.setLight(0xF000F0)
                //.setNormal(0.0F, 0.0F, 1.0F);
    }

    /** 金 → 白熱，跟 HUD 的蓄力環同一套配色。 */
    private static int chargeRingColor(float charge, int alpha) {
        float c = Mth.clamp(charge, 0.0F, 1.0F);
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

    // ------------------------------------------------------------------ 對齊用

    /**
     * 模型的世界旋轉：{@code rotateYXZ(視角)} 之後再套蓄力傾角，
     * 跟 {@link BroomMountRenderer#render} 對模型做的事情一模一樣。
     */
    private static Matrix4f modelRotation(BroomMount broom, float partialTick) {
        Vector3f rotation = broom.getRotation(partialTick);
        Matrix4f matrix = new Matrix4f().rotateYXZ(rotation.y, rotation.x, rotation.z);
        float lean = broom.getVisualLean(partialTick) * Mth.DEG_TO_RAD;
        if (lean != 0.0F) {
            matrix.rotateX(lean);
        }
        return matrix;
    }

    /**
     * 模型座標 → 相機相對世界座標（跟 {@code BroomMountRenderer} 的 PoseStack 同一個變換）。
     */
    private static Vector3f toCameraSpace(EntityRenderDispatcher dispatcher, BroomMount broom, float partialTick,
                                          Matrix4f modelRotation, Vector3f modelPoint) {
        Vector3f point = new Vector3f(modelPoint).sub(0.0F, PIVOT_Y, 0.0F);
        modelRotation.transformPosition(point);
        point.add(0.0F, PIVOT_Y, 0.0F);

        Vec3 base = broom.getPositionA(partialTick).subtract(dispatcher.camera.getPosition());
        return point.add((float) base.x, (float) base.y, (float) base.z);
    }

    /**
     * 把模型矩陣分解成 shader 用的 Euler 角（shader 是 {@code Rz * Ry * Rx}）。
     *
     * <p><b>注意 JOML 的存取子是 column-major 命名</b>：{@code m20()} 指的是
     * column 2、row 0，也就是矩陣寫法的 {@code R[0][2]}，不是 {@code R[2][0]}。
     * 這裡的公式是 {@code R = Rz(z)Ry(y)Rx(x)}：
     * {@code R[2][0] = -sin(y)}、{@code R[2][1] = cos(y)sin(x)}、
     * {@code R[1][0] = sin(z)cos(y)}。</p>
     */
    private static Vector3f toShaderEuler(Matrix4f matrix) {
        // 直行/橫列：m<column><row>
        float r00 = matrix.m00(); // R[0][0]
        float r10 = matrix.m01(); // R[1][0]
        float r20 = matrix.m02(); // R[2][0]
        float r21 = matrix.m12(); // R[2][1]
        float r22 = matrix.m22(); // R[2][2]

        float y = (float) Math.asin(Mth.clamp(-r20, -1.0F, 1.0F));
        float x = (float) Math.atan2(r21, r22);
        float z = (float) Math.atan2(r10, r00);
        return new Vector3f(x, y, z);
    }
}
