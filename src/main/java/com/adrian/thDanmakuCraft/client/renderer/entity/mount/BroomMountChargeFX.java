package com.adrian.thDanmakuCraft.client.renderer.entity.mount;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser.ThunderLaserEffect;
import com.adrian.thDanmakuCraft.client.renderer.raycasting.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.Blend;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;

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
    /** 模型旋轉樞軸的高度：{@code BroomMountModel} 的 main 在 y = 24/16。 */
    private static final float PIVOT_Y = 1.5F;

    // ---- 模型座標錨點（掃帚模型實際幾何，不是猜的） ----
    /** 鬃毛團中心：bone3 扇形（z 0.1~0.6）與 bone22 扇形（z 0.44~1.75）的中段。 */
    private static final Vector3f BRISTLE_CORE = new Vector3f(0.0F, 0.7F, 0.95F);
    /** 鬃毛尾端：bone22 鬃毛最遠到 z ≈ 1.75。 */
    private static final Vector3f BRISTLE_TIP = new Vector3f(0.0F, 0.80F, 1.80F);
    /** 火焰中心：尾端再往後一點，火焰往後拖。 */
    private static final Vector3f PLUME_CENTER = new Vector3f(0.0F, 0.80F, 5.0F);

    // ---- 蓄力 / 釋放的調色（UE 風格的「白熱核心 → 琥珀 → 深紅」三層） ----
    private static final Color CHARGE_CORE_COLOR  = new Color(255, 255, 255, 255); // 白熱核心
    private static final Color CHARGE_AMBER_COLOR = new Color(255, 168, 40, 230);  // 琥珀外殼
    private static final Color CHARGE_RIM_COLOR   = new Color(255, 64, 24, 150);   // 深紅光暈
    private static final Color RELEASE_FLASH_COLOR = new Color(255, 250, 230, 255);
    private static final RandomSource randomSource = RandomSource.create();

    public static final LegacyBufferBuilder BROOM_EFFECT_BUFFER_1 = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder BROOM_EFFECT_BUFFER_2 = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder BROOM_RING_BUFFER = new LegacyBufferBuilder(4096);
    // 原本寫 charge_rings.png，但資源裡只有 charge_ring.png，先用這張
    private static final ResourceLocation CHARGE_RING_TEXTURE = ResourceLocationUtil.thdanmakucraft("textures/entity/mount/charge_ring.png");
    private static final ResourceLocation CHARGE_RING_STREAK_TEXTURE = ResourceLocationUtil.thdanmakucraft("textures/spellcard/eff_line.png");
    public static void render(PoseStack poseStack, MultiBufferSource buffers, EntityRenderDispatcher dispatcher,
                             BroomMount broom, float partialTick) {
        if (ShaderLoader.DANMAKU_RAY_CASTING_SHADER == null) return;
        int viewX = GlStateManager.Viewport.INSTANCE.x();
        int viewY =  GlStateManager.Viewport.INSTANCE.y();
        int viewWidth =  GlStateManager.Viewport.INSTANCE.width();
        int viewHeight =  GlStateManager.Viewport.INSTANCE.height();

        // 第一人稱（自己騎）不畫：這個 target 是整個螢幕大小，貼在相機上會直接糊滿畫面
        Minecraft minecraft = Minecraft.getInstance();
        boolean isClientPlayerFirstPerson = Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON && broom.getControllingPassenger() == minecraft.player;
        /*if () {
            return;
        }*/
        RenderTarget lastRenderTarget = MyRenderTargets.getCurrentWritingRenderTarget();
        Vec3 camPos = dispatcher.camera.getPosition();

        float time = broom.tickCount + partialTick;
        float charge = broom.getSyncedChargeProgress(partialTick);
        final float invertCharge = 1.0f - charge;
        float kick = Mth.clamp((float) (broom.getDeltaMovement().length() - 2.0F) / 4.0F * 1.2f, 0.0F, 1.0F);
        float kick3 = Mth.clamp((float) (broom.getDeltaMovement().length() - 2.0F) / 4.0F * 1.2f, 0.0F, 1.0F);
        float kick2 = Mth.clamp((float) (broom.getDeltaMovement().length() - 1.5F), 0.0F, 1.0F);
        float powKick = (float) Math.pow(kick, 0.6F);

        if (charge < 0.01F && kick <= 0.005F) {
            return;
        }

        //kick = 1.0f;
        float pulse = 1.0F + 0.1F * powKick * Mth.sin(time * 0.55F);
        float aaa = (float) Math.pow(1.0f- kick, 0.6F);

        renderChargeRing(buffers,camPos,broom,partialTick);

        // ---- 對齊：用模型的矩陣把錨點轉到相機相對座標 ----
        Matrix4f modelRotation = modelRotation(broom, partialTick);
        Vector3f core = toCameraSpace(camPos, broom, partialTick, modelRotation, new Vector3f(0.0F, 0.6F, 1.2f));
        Vector3f tip = toCameraSpace(camPos, broom, partialTick, modelRotation, new Vector3f(0.0F, 0.80F, 1.80F));

        // 形狀的朝向：shader 內部是 Rz*Ry*Rx，模型是 Ry*Rx*Rz，
        // 所以把模型矩陣重新分解成 shader 的 Euler，滾轉（壓彎）才不會歪。
        Vector3f baseRotation = toShaderEuler(modelRotation);
        Vector3f flameRotation = toShaderEuler(new Matrix4f(modelRotation).rotateX(Mth.PI * 0.5F));
        Color color = new Color(255, 160, 0, 200).multiply(0.9F * powKick);
        Color color2 = new Color(0, 255, 100, 200).multiply(0.8F * powKick);
        Vector3f scale = new Vector3f(3.0F + 2.0F * aaa, 3.0F + 2.0F * aaa, 4.0F + 6.0F * aaa).mul(pulse);

        BROOM_EFFECT_BUFFER_1.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
        // 1. 蓄力能量：白熱核心 + 琥珀外殼 + 深紅光暈（三層，越蓄越亮越緊）
        if(!isClientPlayerFirstPerson) {
        renderChargeOrb(new VertexBuilder(BROOM_EFFECT_BUFFER_1), core, flameRotation, charge, time);
        // 2. 包住整支掃帚的蓄力光暈（越蓄越小）
        RayCastingHelper.renderShape(
                new VertexBuilder(BROOM_EFFECT_BUFFER_1),
                new Vector3f(core),
                new Vector3f(),
                new Vector3f(6.0F).mul(invertCharge),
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
        }
        BROOM_EFFECT_BUFFER_2.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
        // 4. 蓄力渦流：繞著掃帚的向內螺旋粒子（越蓄轉越快、越收越緊）
        renderSwirl(new VertexBuilder(BROOM_EFFECT_BUFFER_2), core, modelRotation, baseRotation, charge, time);
        if(kick > 0.1f) {
            float boostT = broom.isBoosting() ? broom.getBoostProgress(partialTick) : 0.0F;
            // 5. 釋放震波 + 白閃（只在剛釋放的前段）
            if(!isClientPlayerFirstPerson) {
                renderReleaseShockwave(new VertexBuilder(BROOM_EFFECT_BUFFER_2), core, baseRotation, broom, (float) Math.pow(boostT, 0.6f));
                // 6. 分層排氣火焰（外層橘紅 + 內核白熱）
                renderFlameTrail(broom, partialTick, time, -1.0f + kick3 * 4);
                // 7. 第二層流線
                RayCastingHelper.renderShape(
                        new VertexBuilder(BROOM_EFFECT_BUFFER_2),
                        new Vector3f(tip),
                        baseRotation,
                        scale,
                        color,
                        new Color(0, 0, 0, 0),
                        new Vector4f(0.26F, 1.0F, -0.2F, 2.0F),
                        RayCastingHelper.Shape.ArrowOutLayer);
            }
            renderSpeedStreaks(new VertexBuilder(BROOM_EFFECT_BUFFER_2), dispatcher, broom, partialTick, (float) Math.pow(kick2, 0.6F)* (isClientPlayerFirstPerson ? 2.0f : 1.0f), time);

        }
        RenderTypes.TEST_ELLIPSOID.setupRenderState();
        RenderSystem.depthMask(false);
        MyRenderTargets.BROOM_EFFECT_TARGET.bindWrite(true);
        RenderUtil.drawAndClose(BROOM_EFFECT_BUFFER_2.end());
        RenderSystem.depthMask(true);
        RenderUtil.drawAndClose(BROOM_EFFECT_BUFFER_1.end());
        RenderTypes.TEST_ELLIPSOID.clearRenderState();
        //Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        lastRenderTarget.bindWrite(true);
        GlStateManager._viewport(viewX,viewY,viewWidth,viewHeight);
    }

    public static void renderSwirl(VertexBuilder builder, Vector3f core, Matrix4f modelRotation, Vector3f baseRotation,float charge, float time){
        randomSource.setSeed(54353);
        float charge2 = Math.min(charge * (1.0f + randomSource.nextFloat()), 1.0f);
        float alpha = (float) (charge2);
        float invertCharge = 1.0f - charge;
        int direction = randomSource.nextBoolean() ? 1 : -1;
        if(charge > 0.01f) {
            for (int i = 0; i < 64; ++i) {
                // 2. 包住整支掃帚的蓄力光暈（越蓄越小）
                float radius = 0.2f + (float) ((8.0f + randomSource.nextFloat() * 2.0f) * Math.pow(Math.min(invertCharge + randomSource.nextFloat() * 0.6f, 1.0f), 3.0f)) * invertCharge;
                Vector3f offset = new Vector3f(0.0f, radius, 0.0f)
                        .rotateY(randomSource.nextFloat() * Mth.TWO_PI)
                        .rotateX(randomSource.nextFloat() * Mth.TWO_PI)
                        .rotateZ(randomSource.nextFloat() * Mth.TWO_PI + direction * time * (0.2f + randomSource.nextFloat() * 0.2f)
                        ).mul(new Vector3f(1.0f, 1.0f, 0.3f));
                RayCastingHelper.renderShape(
                        builder,
                        new Vector3f(core).add(modelRotation.transformPosition(offset)),
                        baseRotation,
                        new Vector3f(0.2F).mul(invertCharge).add(new Vector3f(0.1F)),
                        new Color(255, 160, 0, 200).multiply(alpha * 0.6F),
                        new Color(255, 255, 255, 200).multiply(alpha * 0.6F),
                        new Vector4f(0.6F, 1.0F, -0.2F, 2.0F),
                        RayCastingHelper.Shape.Ellipsoid);
            }
        }
    }
    public static void renderFlameTrail(BroomMount broom, float partialTick, float time, float strength){
        MyRenderTargets.THUNDER_LASER_TEXTURE_BUFFER_TARGET.setClearColor(0.0f,0.0f,0.0f,0.0f);
        MyRenderTargets.THUNDER_LASER_TEXTURE_BUFFER_TARGET.clear(true);
        MyRenderTargets.THUNDER_LASER_TEXTURE_BUFFER_TARGET.bindWrite(true);
        RenderType renderType = RenderTypes.RENDER_TYPE_BROOM_RING.apply(
                new RenderTypes.RENDER_TYPE_2D_DANMAKU_CONTEXT(CHARGE_RING_TEXTURE, THBlendMode.getBlendMode(Blend.add))
        );
        BROOM_TRAIL_BUFFER.begin(renderType.mode(), renderType.format());
        VertexBuilder builder = new VertexBuilder(BROOM_TRAIL_BUFFER);
        float length = renderRibbonTrail(builder, broom.nodeManager[0].getAllNodes(), 2.0f, partialTick,1.0f,true);
        ThunderLaserEffect.renderThunderLaserTexture(length*0.2f, 200, time, 3.0f,strength);
        MyRenderTargets.BROOM_EFFECT_TARGET.bindWrite(true);
        renderType.setupRenderState();
        RenderSystem.setShaderTexture(0, MyRenderTargets.THUNDER_LASER_TEXTURE_BUFFER_TARGET.getColorTextureId());
        RenderSystem.disableCull();
        RenderUtil.drawAndClose(BROOM_TRAIL_BUFFER.end());
    }

    public static void renderChargeRing(MultiBufferSource buffers, Vec3 camPos,
                                        BroomMount broom, float partialTick){
        float boostT = broom.isBoosting() ? broom.getBoostProgress(partialTick) : 0.0F;
        //float release = broom.isBoosting() ? (1.0F - boostT) : 0.0F;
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
        Vector3f center = toCameraSpace(camPos, broom, partialTick, rotation, new Vector3f(0.0F, 0.7F, 1.2F));
        Vector3f center2 = toCameraSpace(camPos, broom, partialTick, rotation, new Vector3f(0.0F, 0.7F, 1.23F));
        ringQuad(builder, center, right, up, finalRadius, spin,
                new Color(250, 255, 120, (int) (255.0F * charge)));

        ringQuad(builder, center2, right, up, finalRadius * 0.78f, -spin,
                new Color(250, 255, 120, (int) (255.0F * charge)));
        renderType.setupRenderState();
        RenderUtil.drawAndClose(BROOM_RING_BUFFER.end());
        BROOM_RING_BUFFER.begin(renderType.mode(),renderType.format());
        float streakSpin = time * (0.25F + 0.15F * charge);
        for (int i = 0; i < 3; i++) {
            Vector3f center3 = toCameraSpace(camPos, broom, partialTick, rotation, new Vector3f(0.0F, 0.7F, 1.4f + i * 0.26f));
            float streakRadius = finalRadius * (0.66F + 0.16F * i);
            float streakWidth = 0.8f;
            float layerSpin = streakSpin * (i % 2 == 0 ? 1.0F : -1.0F) * (1.0F + 0.35F * i);
            ringStreak(builder, center3, right, up, forward, streakWidth, streakRadius, layerSpin,
                    new Color(255, 255, 20, Math.max(0, (int) (180.0f * Math.pow(charge,2.0f + i)))));
        }
        RenderSystem.setShaderTexture(0, CHARGE_RING_STREAK_TEXTURE);
        RenderUtil.drawAndClose(BROOM_RING_BUFFER.end());
        renderType.clearRenderState();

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
    // ------------------------------------------------------------------ 帶 UV 的拖尾 ribbon

    /** 拖尾專用 buffer（POSITION_TEX，只寫位置和 UV，沒有顏色）。 */
    public static final LegacyBufferBuilder BROOM_TRAIL_BUFFER = new LegacyBufferBuilder(8192);

    /** 拖尾截面取樣位置（× 半寬），跟 curvy laser 的 ribbon 同一套。 */
    private static final float[] TRAIL_OFFSETS = {-1.0F, -0.5F, 0.0F, 0.5F, 1.0F};
    /** 對應的 alpha 倍率（邊緣透明 → 中心不透明）。 */
    private static final float[] TRAIL_ALPHAS = {0.0F, 0.5F, 1.0F, 0.5F, 0.0F};

    /**
     * 螢幕空間的拖尾 ribbon。
     *
     * <p>幾何跟 curvy laser 的 ribbon 一樣：每個點算一個「切線 × 視線」的側向向量，
     * 產生左右兩個頂點，相鄰兩點用一個 quad 連起來，所以條帶永遠正面對相機。</p>
     *
     * <p>差別是這裡<b>只寫 Position + UV0，沒有顏色</b>——外觀完全交給貼圖決定。</p>
     *
     * <p>UV 配置：<br>
     * U 沿著拖尾方向（0 → {@code uTiles}），貼圖的長軸會跟著拖尾走；<br>
     * V 橫跨寬度（0 = +side 那一邊、1 = -side 那一邊）。</p>
     *
     * <p>寬度從 head（{@code points[0]}）的 {@code halfWidth} 線性收到 tail 的 0。
     * 點的位置必須是<b>相機相對座標</b>（跟這個類別裡其他 FX 一樣）。</p>
     *
     * @param nodes    拖尾的點，{@code points[0]} 是頭（最新的位置）
     * @param halfWidth 頭的半寬
     * @param uTiles    U 方向要平鋪幾次
     */
    /**
     * 螢幕空間的拖尾 ribbon（帶 UV，外觀交給貼圖）。
     *
     * <p>結構跟 {@code THCurvyLaserRenderer#renderRibbonCurvedLaser} 完全一樣：
     * 先把每個 node 的位置 / 寬度 / 側向向量算成陣列，再用 5 個截面取樣點
     * （-1 / -0.5 / 0 / 0.5 / 1 倍半寬）把相鄰 node 連成一整條連續的條帶。</p>
     *
     * <p>側向向量是「切線 x 視線」，視線用每個 node 自己的 {@code -position}
     * （座標是相機相對座標，相機在原點），所以條帶永遠朝相機。</p>
     *
     * <p>差別只有：這裡頂點寫的是 UV + alpha，不是顏色 —— 外觀完全由貼圖決定。
     * U 沿著拖尾（從 1 往 0 遞減，順便當淡出），V 橫跨寬度。</p>
     *
     * @param nodes     拖尾的 node，nodes[0] 是頭
     * @param halfWidth 頭的半寬
     * @param partialTick 位置插值用的部分 tick
     * @param alpha     整體透明度
     */
    public static float renderRibbonTrail(VertexBuilder builder, List<THCurvyLaser.NodeManager.LaserNode> nodes,
                                         float halfWidth, float partialTick, float alpha, boolean evenlyUv) {
        int count = nodes.size();
        if (count < 2) {
            return 0.0f;
        }

        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();

        Vector3f[] points = new Vector3f[count];
        Vector3f[] sides = new Vector3f[count];
        float[] widths = new float[count];

        for (int i = 0; i < count; i++) {
            points[i] = nodePos(nodes, camPos, i, partialTick);

            float w = nodes.get(i).getWidth();
            widths[i] = Math.max(w < 0.0F ? halfWidth : w, 1.0e-3F) * ribbonTaper(i, count);
        }
        for (int i = 0; i < count; i++) {
            Vector3f tangent;
            if (i == 0) {
                tangent = new Vector3f(points[1]).sub(points[0]);
            } else if (i == count - 1) {
                tangent = new Vector3f(points[count - 1]).sub(points[count - 2]);
            } else {
                tangent = new Vector3f(points[i + 1]).sub(points[i - 1]);
            }
            if (tangent.lengthSquared() < 1.0e-8F) {
                tangent.set(0.0F, 0.0F, 1.0F);
            }
            tangent.normalize();

            // 相機在原點：視線方向 = -位置
            Vector3f view = new Vector3f(points[i]).negate();
            if (view.lengthSquared() < 1.0e-8F) {
                view.set(0.0F, 0.0F, 1.0F);
            } else {
                view.normalize();
            }

            Vector3f side = new Vector3f(tangent).cross(view);
            if (side.lengthSquared() < 1.0e-6F) {
                // 幾乎正對相機：改用世界上方向 x 切線
                side.set(new Vector3f(0.0F, 1.0F, 0.0F).cross(tangent));
            }
            if (side.lengthSquared() < 1.0e-6F) {
                side.set(1.0F, 0.0F, 0.0F);
            }
            side.normalize();
            sides[i] = side;
        }

        final int slices = TRAIL_OFFSETS.length;
        float u = 1.0F;
        float trailLength = 0.0f;
        float[] nodeDist = new float[count-1];
        for (int i = 0; i < count; i++) {
            if (i < count - 1) {
                float dist = points[i].distance(points[i+1]);
                nodeDist[i] = dist;
                trailLength += dist;
            }
        }

        for (int i = 0; i + 1 < count; i++) {
            Vector3f pA = points[i];
            Vector3f pB = points[i + 1];
            Vector3f sA = sides[i];
            Vector3f sB = sides[i + 1];
            float wA = widths[i];
            float wB = widths[i + 1];

            float segmentLength = nodeDist[i];
            if (segmentLength < 1.0e-4F) {
                // node 重疊（例如剛召喚時整條拖尾都疊在原點）：不要產生退化 quad
                continue;
            }
            float uB;
            if(evenlyUv) {
                uB = u - segmentLength / count;
            }else {
                uB = u - segmentLength / trailLength;
            }

            for (int s = 0; s + 1 < slices; s++) {
                float o0 = TRAIL_OFFSETS[s];
                float o1 = TRAIL_OFFSETS[s + 1];
                float v0 = (o0 + 1.0F) * 0.5F;
                float v1 = (o1 + 1.0F) * 0.5F;

                float ax0 = pA.x + sA.x * wA * o0;
                float ay0 = pA.y + sA.y * wA * o0;
                float az0 = pA.z + sA.z * wA * o0;
                float ax1 = pA.x + sA.x * wA * o1;
                float ay1 = pA.y + sA.y * wA * o1;
                float az1 = pA.z + sA.z * wA * o1;

                float bx0 = pB.x + sB.x * wB * o0;
                float by0 = pB.y + sB.y * wB * o0;
                float bz0 = pB.z + sB.z * wB * o0;
                float bx1 = pB.x + sB.x * wB * o1;
                float by1 = pB.y + sB.y * wB * o1;
                float bz1 = pB.z + sB.z * wB * o1;

                builder.vertex(ax0, ay0, az0).uv(u, v0).color(1.0F, 1.0F, 1.0F, alpha * u).endVertex();
                builder.vertex(ax1, ay1, az1).uv(u, v1).color(1.0F, 1.0F, 1.0F, alpha * u).endVertex();
                builder.vertex(bx1, by1, bz1).uv(uB, v1).color(1.0F, 1.0F, 1.0F, alpha * uB).endVertex();
                builder.vertex(bx0, by0, bz0).uv(uB, v0).color(1.0F, 1.0F, 1.0F, alpha * uB).endVertex();
            }

            u = uB;
        }
        return trailLength;
    }

    /** 兩端收窄：端點是原半徑的 35%，中間是 100%（跟 curvy laser 的 ribbon 同一套）。 */
    private static float ribbonTaper(int index, int count) {
        if (count <= 2) {
            return 1.0F;
        }
        float t = index / (float) (count - 1);
        return 0.35F + 0.65F * Mth.sin(t * Mth.PI);
    }

    /** node 的世界座標（用 offset position，跟雷射本身畫的位置一致）。 */
    private static Vector3f nodePos(List<THCurvyLaser.NodeManager.LaserNode> nodes, Vec3 camPos ,int index, float partialTick) {
        Vec3 pos = nodes.get(index).getOffsetPosition(partialTick).subtract(camPos);
        return new Vector3f((float) pos.x, (float) pos.y, (float) pos.z);
    }

    /**
     * 螢幕空間的側向向量：切線 x 視線。
     *
     * <p>{@code viewDir} 是整條拖尾共用的固定方向（相機 forward 的反向），不是每個點各算，
     * 否則長拖尾會因為每個 node 的視角不同而扭成波浪狀。</p>
     *
     * <p>拖尾幾乎沿著視線時，「切線 x 視線」會趨近 0，條帶會縮成看不到的一條線；
     * 所以這附近平滑地混到相機右方向，並在完全退化時沿用上一個 side。</p>
     */
    private static Vector3f ribbonSide(Vector3f tangent, Vector3f viewDir, Vector3f cameraRight, Vector3f fallback) {
        if (tangent.lengthSquared() < 1.0e-8F) {
            return new Vector3f(fallback != null ? fallback : cameraRight);
        }
        tangent.normalize();

        Vector3f side = new Vector3f(tangent).cross(viewDir);
        float length = side.length();
        if (length < 1.0e-4F) {
            return new Vector3f(fallback != null ? fallback : cameraRight);
        }
        side.mul(1.0F / length);

        final float threshold = 0.25F;
        if (length < threshold) {
            float t = length / threshold;
            side.mul(t).add(new Vector3f(cameraRight).mul(1.0F - t)).normalize();
        }
        return side;
    }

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
    public static Matrix4f modelRotation(BroomMount broom, float partialTick) {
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
    public static Vector3f toCameraSpace(Vec3 camPos, BroomMount broom, float partialTick,
                                          Matrix4f modelRotation, Vector3f modelPoint) {
        Vector3f point = new Vector3f(modelPoint).sub(0.0F, PIVOT_Y, 0.0F);
        modelRotation.transformPosition(point);
        point.add(0.0F, PIVOT_Y, 0.0F);

        Vec3 base = broom.getPositionA(partialTick).subtract(camPos);
        return point.add((float) base.x, (float) base.y, (float) base.z);
    }

    public static Vec3 toModelPos(BroomMount broom, float partialTick,
                                         Matrix4f modelRotation, Vector3f modelPoint) {
        Vector3f point = new Vector3f(modelPoint).sub(0.0F, PIVOT_Y, 0.0F);
        modelRotation.transformPosition(point);
        point.add(0.0F, PIVOT_Y, 0.0F);

        Vec3 base = broom.getPositionA(partialTick);
        Vec3 point_ = new Vec3(point.x, point.y, point.z);
        return point_.add((float) base.x, (float) base.y, (float) base.z);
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

    // ------------------------------------------------------------------ 蓄力 / 釋放

    /** 蓄力能量：白熱核心 + 琥珀外殼 + 深紅光暈，三層疊出 UE 式的體積感。 */
    private static void renderChargeOrb(VertexBuilder builder, Vector3f center, Vector3f rotation,
                                        float charge, float time) {
        float grow = Mth.clamp((float) Math.pow(charge,1.2f), 0.0F, 1.0F);
        float pulse = 1.0F + 0.06F * Mth.sin(time * 1.7F);

        // 1) 白熱核心：越小越亮
        RayCastingHelper.renderShape(builder, new Vector3f(center), rotation,
                new Vector3f( 0.4F * grow,0.5F * grow,0.4F * grow).mul(pulse),
                CHARGE_CORE_COLOR.multiply(0.75F + 0.25F * grow),
                CHARGE_CORE_COLOR,
                new Vector4f(0.5F, 1.2F, -0.4F, 2.0F),
                RayCastingHelper.Shape.Ellipsoid);

        // 2) 琥珀外殼：中層
        RayCastingHelper.renderShape(builder, new Vector3f(center), rotation,
                new Vector3f(0.9F + 1.1F * grow).mul(pulse),
                CHARGE_AMBER_COLOR.multiply(grow * 0.85F),
                new Color(0, 0, 0, 0),
                new Vector4f(0.55F, 1.5F, -0.35F, 2.0F),
                RayCastingHelper.Shape.Ellipsoid);

        // 3) 深紅光暈：最外層，很淡但範圍大
        RayCastingHelper.renderShape(builder, new Vector3f(center), rotation,
                new Vector3f(0.4F + 2.4F * grow),
                CHARGE_RIM_COLOR.multiply(grow * 0.55F),
                new Color(0, 0, 0, 0),
                new Vector4f(0.65F, 1.0F, -0.25F, 2.5F),
                RayCastingHelper.Shape.Ellipsoid);
    }

    /** 蓄力渦流：繞著掃帚的向內螺旋粒子，越蓄轉越快、收得越緊。 */
    private static void renderChargeSwirl(VertexBuilder builder, Vector3f core, Matrix4f modelRotation,
                                          Vector3f baseRotation, float charge, float time) {
        if (charge <= 0.02F) {
            return;
        }
        int count = 72;
        float converge = 1.0F - charge;
        float shellRadius = 1.0F + 2.6F * converge;
        float spin = time * (0.6F + 3.2F * charge);

        for (int i = 0; i < count; i++) {
            float golden = i * 2.39996323F;
            float theta = golden + spin;
            float r = shellRadius * (0.85F + 0.15F * Mth.sin(golden * 3.7F + time));

            Vector3f offset = new Vector3f(
                    Mth.cos(theta) * r,
                    Mth.sin(theta) * r * 0.82F,
                    Mth.sin(golden * 1.3F + time * 0.8F) * shellRadius * 0.45F);

            float particleSize = 0.12F + 0.20F * charge;
            RayCastingHelper.renderShape(builder,
                    new Vector3f(core).add(modelRotation.transformPosition(offset)),
                    baseRotation,
                    new Vector3f(particleSize),
                    CHARGE_AMBER_COLOR.multiply(charge * 0.75F),
                    CHARGE_CORE_COLOR.multiply(charge * 0.6F),
                    new Vector4f(0.5F, 1.4F, -0.3F, 2.0F),
                    RayCastingHelper.Shape.Ellipsoid);
        }
    }

    /** 釋放震波：剛釋放時的一圈擴張圓盤 + 中心白閃，快速淡出。 */
    private static void renderReleaseShockwave(VertexBuilder builder, Vector3f center, Vector3f baseRotation, BroomMount broom, float boostT) {
        if (!broom.isBoosting() || boostT <= 0.0F || boostT >= 1.0F) {
            return;
        }
        float fade = 1.0F - boostT;
        float radius = 0.6F + boostT * 9.0F;

        // 擴張圓盤（純白 → 淡橙，越擴越淡）
        RayCastingHelper.renderShape(builder,
                new Vector3f(center),
                new Vector3f(baseRotation).add(Mth.HALF_PI,0.0f,0.0f),
                new Vector3f(radius, 0.6f, 0.5f),
                RELEASE_FLASH_COLOR.multiply(0.6F * fade),
                new Color(0, 0, 0, 0),
                new Vector4f(0.6F, 1.0F, -0.1F, 2.0F),
                RayCastingHelper.Shape.Torus);

        // 中心白閃：瞬間最亮，平方衰減
        RayCastingHelper.renderShape(builder, new Vector3f(center), new Vector3f(),
                new Vector3f(1.2F + 0.8F * fade),
                RELEASE_FLASH_COLOR.multiply(0.5f*fade * fade),
                RELEASE_FLASH_COLOR.multiply(0.5f*fade),
                new Vector4f(0.4F, 1.2F, -0.4F, 2.0F),
                RayCastingHelper.Shape.Ellipsoid);
    }

    /** 分層排氣火焰：外層橘紅 + 內核白熱，帶 flicker。 */
    private static void renderExhaustFlame(VertexBuilder builder, Vector3f plume, Vector3f flameRotation,
                                           float kick, float time) {
        float flicker = 1.0F + 0.12F * Mth.sin(time * 0.9F) + 0.06F * Mth.sin(time * 2.3F);

        RayCastingHelper.renderShape(builder, new Vector3f(plume), flameRotation,
                new Vector3f(1.0F, 7.5F * kick, 1.0F).mul(flicker),
                new Color(255, 120, 20, 190).multiply(kick * 0.85F),
                new Color(0, 0, 0, 0),
                new Vector4f(0.4F, 1.6F, -0.3F, 2.0F),
                RayCastingHelper.Shape.Flame);

        RayCastingHelper.renderShape(builder, new Vector3f(plume), flameRotation,
                new Vector3f(0.45F, 4.5F * kick, 0.45F).mul(flicker),
                new Color(255, 250, 230, 220).multiply(kick),
                new Color(255, 255, 255, 255).multiply(kick * 0.8F),
                new Vector4f(0.45F, 1.2F, -0.4F, 2.0F),
                RayCastingHelper.Shape.Flame);
    }

    // ------------------------------------------------------------------ 衝刺速度線

    /**
     * 衝刺時環繞玩家、往後掃的細長光條。
     *
     * <p>位置是「相對於玩家」的圓柱分佈（半徑 1.1～4.5 格），軸向位置用時間做取模捲動，
     * 所以每條光條會從前方掃到後方；兩端用 fade 淡入淡出，不會看到跳變。</p>
     *
     * <p>用 {@link RayCastingHelper#renderShapeCapsule} 畫：quad 貼著線段，成本很低。</p>
     */
    private static void renderSpeedStreaks(VertexBuilder builder, EntityRenderDispatcher dispatcher,
                                           BroomMount broom, float partialTick, float kick, float time) {
        if (kick <= 0.08F) {
            return;
        }

        Vec3 motion = broom.getDeltaMovement();
        if (motion.lengthSqr() < 1.0e-4) {
            return;
        }
        Vec3 forward = motion.normalize();

        Vec3 reference = Math.abs(forward.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 right = forward.cross(reference).normalize();
        Vec3 up = right.cross(forward).normalize();

        Vec3 camPos = dispatcher.camera.getPosition();
        Vec3 base = broom.getPositionA(partialTick).subtract(camPos);

        // 膠囊的 local Z 要對到速度方向（跟 curvy laser 同一套 Euler 慣例）
        //Vec2 angles = THObject.VectorAngleToRadAngle(forward);
        //Vec2 angles = new Vec2(broom.getRotation(partialTick).x, broom.getRotation(partialTick).y);
        Vector3f rot_ = broom.getRotation(partialTick);
        Vector3f rotation = new Vector3f(rot_.x, rot_.y, 0.0F);

        float speed = 1.5F + 4.0F * kick;      // 往後掃的速度（格 / tick）
        float spacing = 7.5F;                  // 軸向分佈長度
        float length = 1.2F + 3.4F * kick;     // 光條長度
        float radius = 0.035F + 0.03F * kick;  // 光條粗細
        int count = 18;

        for (int i = 0; i < count; i++) {
            float seed = hash(i * 37 + 11);
            float seed2 = hash(i * 53 + 5);

            float angle = seed * Mth.TWO_PI + time * 0.02F;
            float ringRadius = 1.1F + seed2 * 3.4F;

            float phase = (time * speed + seed * spacing * 0.3F) % spacing;
            float along = spacing * 0.5F - phase;

            Vec3 center = base
                    .add(right.scale(Mth.cos(angle) * ringRadius))
                    .add(up.scale(Mth.sin(angle) * ringRadius))
                    .add(forward.scale(along * 0.5f));
            Vec3 head = center.add(forward.scale(length * 0.5F));
            Vec3 tail = center.subtract(forward.scale(length * 0.5F));

            // 兩端淡出，避免捲動回捲時突然出現
            float fade = 1.0F - Math.abs(along) / (spacing * 0.5F);
            int alpha = (int) (215.0F * kick * Mth.clamp(fade * 1.8F, 0.0F, 1.0F));
            if (alpha <= 2) {
                continue;
            }

            RayCastingHelper.renderShapeCapsule(
                    builder,
                    new Vector3f((float) head.x, (float) head.y, (float) head.z),
                    new Vector3f((float) tail.x, (float) tail.y, (float) tail.z),
                    radius,
                    rotation,
                    new Vector3f(radius, radius, length * 0.5F),
                    new Color(255, 236, 205, alpha),
                    new Color(255, 255, 255, 0),
                    new Vector4f(0.4F, 2.0F, -0.3F, 1.0F),
                    RayCastingHelper.Shape.Ellipsoid);
        }
    }

    private static float hash(int i) {
        float x = Mth.sin(i * 12.9898F + 78.233F) * 43758.5453F;
        return x - Mth.floor(x);
    }


}
