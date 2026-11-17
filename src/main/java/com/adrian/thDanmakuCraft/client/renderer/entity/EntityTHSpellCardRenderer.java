package com.adrian.thDanmakuCraft.client.renderer.entity;

import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.client.renderer.*;
import com.adrian.thDanmakuCraft.client.renderer.shape.SphereVertexHelper;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.util.ConstantUtil;
import com.adrian.thDanmakuCraft.util.IImage;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.danmaku.THObjectContainer;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.Blend;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.adrian.thDanmakuCraft.world.entity.spellcard.EntityTHSpellCard;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader.NORMAL_MAP_SHADER;

public class EntityTHSpellCardRenderer extends EntityTHObjectContainerRenderer<EntityTHSpellCard>{
    public EntityTHSpellCardRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(@NotNull EntityTHSpellCard entity, float rotationX, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource bufferSource, int combinedOverlay) {
        super.render(entity, rotationX, partialTicks, poseStack, bufferSource, combinedOverlay);
        THObjectContainer container = entity.getContainer();
        if(container.isSpellCard() && (container.shouldRenderMagicAura || container.shouldRenderLineAura)) {
            renderSpellCardAura(entity,container, poseStack, entity.getPosition(partialTicks), partialTicks);
        }
    }

    private static final LegacyBufferBuilder MAGIC_SQUARE_BUFFER = new LegacyBufferBuilder(4096);
    private static final LegacyBufferBuilder AURA_BUFFER = new LegacyBufferBuilder(4096);
    private static final LegacyBufferBuilder BACKGROUND_WARP_EFFECT_BUFFER = new LegacyBufferBuilder(4096);
    private static final LegacyBufferBuilder BACKGROUND_WARP_EFFECT_DEPTH_BUFFER = new LegacyBufferBuilder(4096);

    private static final IImage.Image spellCardAura = new IImage.Image(ResourceLocationUtil.thdanmakucraft("textures/spellcard/eff_line.png"), 0.0f, 0.0f, 1.0f, 1.0f);
    private static final IImage.Image SPELLCARD_MAGIC_SQUARE = new IImage.Image(ResourceLocationUtil.thdanmakucraft("textures/spellcard/eff_magicsquare.png"), 0.0f, 0.0f, 1.0f, 1.0f);
    public void renderSpellCardAura(EntityTHSpellCard spellCard, THObjectContainer container, PoseStack poseStack, Vec3 pos, float partialTicks){
        IImage.Image image = SPELLCARD_MAGIC_SQUARE;
        Color color = new Color(255,255,255,120);
        Vec2 uvStart = image.getUVStart();
        Vec2 uvEnd =   image.getUVEnd();
        float timer = container.getTimer()+partialTicks;
        float rotate = (timer)/10.0f;
        float time = 30.0f;
        float open = timer > time ? 1.0f : (float) Math.pow(Math.min(timer / time,1.0f),0.8f);
        float close = timer < container.getLifetime()-time ? 1.0f : 1.0f - (float) Math.pow(Math.clamp((timer-container.getLifetime()+time) / time,0.0f,1.0f),2.0f);
        float timeLeft = 1.0f - (container.getTimer()-1.0f+partialTicks)/container.getLifetime();
        Vec2 faceCamRotation = THObject.VectorAngleToRadAngle(this.getRenderDispatcher().camera.getPosition().vectorTo(pos));
        Vec2 scale = Vec2.ONE
                .scale(8.0f + 0.8f*Mth.cos(timer/8.0f))
                .scale(open*close);
        if(container.shouldRenderMagicAura) {
            {
                poseStack.pushPose();
                PoseStack.Pose pose = poseStack.last();
                Vec2 rot = THObject.VectorAngleToRadAngle(spellCard.paramsForRender.lastMagicSquareRotation.lerp(spellCard.paramsForRender.magicSquareRotation,Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)));
                /*poseStack.mulPose(this.getRenderDispatcher().cameraOrientation()
                        .rotateZ(rotate));*/
                poseStack.mulPose(new Quaternionf()
                        .rotateY(rot.y - Mth.cos(timer/60.0f)  * (0.8f + 0.2f* Mth.sin(timer/80.0f)))
                        .rotateX(-rot.x + Mth.sin(timer/40.0f) * 0.5f)
                        .rotateZ(rotate));
                //poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                VertexBuilder vertexBuilder = new VertexBuilder(MAGIC_SQUARE_BUFFER);
                vertexBuilder.positionUVColor(pose.pose(), -scale.x, -scale.y, 0.0f, uvStart.x, uvEnd.y, color);
                vertexBuilder.positionUVColor(pose.pose(), scale.x, -scale.y, 0.0f, uvStart.x, uvStart.y, color);
                vertexBuilder.positionUVColor(pose.pose(), scale.x, scale.y, 0.0f, uvEnd.x, uvStart.y, color);
                vertexBuilder.positionUVColor(pose.pose(), -scale.x, scale.y, 0.0f, uvEnd.x, uvEnd.y, color);
                poseStack.popPose();
            }
        }

        if(container.shouldRenderLineAura){
            final float radius0 = 15.0f;
            int sample = 12;
            color = new Color(180,180,255,120);
            time = 40.0f;
            //open = timer > time ? 1.0f : (float) Math.pow(Math.min(timer / time,1.0f),0.8f);
            close = timer < container.getLifetime()-time ? 1.0f : 1.0f - (float) Math.pow(Math.clamp((timer-(container.getLifetime()-20)) / time,0.0f,1.0f),3.0f);
            float width = 1.6f * timeLeft * 1.4f;
            float width2 = width*3.0f;
            float num = 4.0f;
            float radius = (radius0 + 10.0f) * open*close * timeLeft;
            uvStart = new Vec2(1.0f / 8.0f * (5), 0.0f);
            uvEnd = new Vec2(1.0f / 8.0f * (5+1), 1.0f);

            poseStack.pushPose();
                PoseStack.Pose pose2 = poseStack.last();
                poseStack.mulPose(new Quaternionf().rotateY(faceCamRotation.y).rotateX(-faceCamRotation.x).rotateZ(-rotate*2.0f));
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                for (int i = 0; i < sample; i++) {
                    Vec3 vec3 = new Vec3(0.0f, radius, 0.0f);
                    Vector3f rotation = vec3.zRot((float) (i * Math.PI * 2.0f / sample)).toVector3f();
                    Vector3f rotation2 = vec3.zRot((float) ((i + 1) * Math.PI * 2.0f / sample)).toVector3f();
                    Vector3f rotation3 = vec3.add(0.0f, width2, 0.0f).zRot((float) ((i + 1) * Math.PI * 2.0f / sample)).toVector3f();
                    Vector3f rotation4 = vec3.add(0.0f, width2, 0.0f).zRot((float) ((i) * Math.PI * 2.0f / sample)).toVector3f();
                    float v1 = i / (sample / num);
                    float v2 = (i + 1) / (sample / num);
                    VertexBuilder vertexBuilder = new VertexBuilder(AURA_BUFFER);
                    vertexBuilder.positionUVColor(pose2.pose(), rotation, uvStart.x, v1, color);
                    vertexBuilder.positionUVColor(pose2.pose(), rotation2, uvStart.x, v2, color);
                    vertexBuilder.positionUVColor(pose2.pose(), rotation3, uvEnd.x, v2, color);
                    vertexBuilder.positionUVColor(pose2.pose(), rotation4, uvEnd.x, v1, color);
                }
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(new Quaternionf()
                    .rotateY(rotate/6.0f)
                    .rotateX(rotate/6.0f)
            );
            num = 8.0f;
            int aaa = 4;
            sample = 24;

            float rotateOffset = Mth.PI/4.0f + timer / 6.0f;
            for (int g=0;g<=2;g++) {
                radius = (radius0+g*2.0f) * open*close * timeLeft;
                poseStack.pushPose();
                PoseStack.Pose pose = poseStack.last();
                poseStack.mulPose(new Quaternionf()
                        .rotateY(Math.min(g,1)*Mth.PI/2.0f + (float) Math.pow(-1,(g+1))*timer/30.0f)
                        .rotateX(Math.max(g-1,0)*Mth.PI/2.0f  + (float) Math.pow(-1,(g+2))*timer/30.0f)
                        .rotateZ(rotate*2));
                Vector3f vec3f = new Vector3f(0.0f, radius + width/2, 0.0f);
                Vector3f _cos = new Vector3f(0.0f,0.0f,width/2);
                for (int i = 0; i < sample; i++) {
                    float v1 = i / (sample / num);
                    float v2 = (i + 1) / (sample / num);
                    uvStart = new Vec2(1.0f / 8.0f * ((2-g)), 0.0f);
                    uvEnd = new Vec2(1.0f / 8.0f * (2-g+1), 1.0f);
                    for (int s = 0; s < aaa; s++) {
                        VertexBuilder vertexBuilder = new VertexBuilder(AURA_BUFFER);
                        Vector3f cos  = _cos.rotateX(s*(Mth.PI*2.0f/aaa) + rotateOffset, new Vector3f());
                        Vector3f cos2 = _cos.rotateX((s+1)*(Mth.PI*2.0f/aaa) + rotateOffset , new Vector3f());

                        Vector3f add1 = vec3f.add(cos,new Vector3f());
                        Vector3f add2 = vec3f.add(cos2,new Vector3f());
                        float rot1 = (float) (i * Math.PI * 2.0f / sample);
                        float rot2 = (float) ((i + 1) * Math.PI * 2.0f / sample);

                        Vector3f pos1 = add1.rotateZ(rot1, new Vector3f());
                        Vector3f pos2 = add1.rotateZ(rot2, new Vector3f());
                        Vector3f pos3 = add2.rotateZ(rot2, new Vector3f());
                        Vector3f pos4 = add2.rotateZ(rot1, new Vector3f());
                        vertexBuilder.positionUVColor(pose.pose(), pos1, uvStart.x, v1, color);
                        vertexBuilder.positionUVColor(pose.pose(), pos2, uvStart.x, v2, color);
                        vertexBuilder.positionUVColor(pose.pose(), pos3, uvEnd.x, v2, color);
                        vertexBuilder.positionUVColor(pose.pose(), pos4, uvEnd.x, v1, color);
                    }
                }
                poseStack.popPose();
            }
            poseStack.popPose();
        }

        if(container.shouldApplyBackgroundWarpEffect){
            time = 60.0f;
            float radius = 120.0f;
            float value = (float) (-Math.pow(-Math.min(timer / time,1.0f)+1, 2.3)+1);
            float open2 = timer > time ? 1.0f : value;
            float rad = radius*open2*close*Mth.lerp((float)Math.pow(Math.max(timeLeft,0.0f),1),0.4f,1.0f);
            renderBackgroundWarpEffect(
                    spellCard,
                    container,
                    poseStack,
                    pos,
                    partialTicks,
                    rad,
                    open*close);
        }
    }

    public static void renderBackgroundWarpEffect(EntityTHSpellCard spellCard, THObjectContainer container, PoseStack poseStack, Vec3 pos, float partialTicks, float radius, float alpha){
        //float radius = 40.0f;
        //poseStack.translate(pos.x,pos.y,pos.z);
        final Color color2 = new Color(255,0,200, (int) (180*alpha));
        //out layer
        /*if(true) {
            final VertexBuilder builder = new VertexBuilder(BACKGROUND_WARP_EFFECT_DEPTH_BUFFER);
            new SphereVertexHelper(
                    poseStack.last().pose(), poseStack.last().normal(),
                    ConstantUtil.VECTOR3F_ZERO, new Vector3f(radius, radius, radius),
                    32, 32, 1.0f, false,
                    new Color(255, 255, 255, 255),
                    new Color(255, 255, 255, 255), false, false)
                    .vertex((vertexPos, normal, color) -> {
                        builder.vertex(vertexPos).normal(normal).endVertex();
                    });
        }
        RenderUtil.enableCull();
        if(true) {
            final VertexBuilder builder = new VertexBuilder(BACKGROUND_WARP_EFFECT_BUFFER);
            new SphereVertexHelper(poseStack.last().pose(), poseStack.last().normal(),
                    ConstantUtil.VECTOR3F_ZERO, new Vector3f(radius, radius, radius),
                    32, 32, 1.0f, false,
                    new Color(255,255,255,255),
                    new Color(255,255,255,255), true, false
            ).vertex((vertexPos,normal,color)->
                    builder.vertex(vertexPos).normal(normal).color(color2).endVertex());
        }
        RenderUtil.enableCull();*/
        VertexBuilder b = new VertexBuilder(BACKGROUND_WARP_EFFECT_BUFFER);
        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vector3f center = container.getPosition().subtract(camPos).toVector3f();
        float[][] quad = {
                {0.0f,0.0f},
                {1.0f,0.0f},
                {1.0f,1.0f},
                {0.0f,1.0f},
        };
        for (int i = 0; i < 4; i++) {b
                .vertex(quad[i][0],quad[i][1],-1.0f)
                .vertex(center)
                .vertex(new Vector3f(radius))
                .color(color2)
                .endVertex();
        }
    }

    public static void beforeRenderEntities(LevelRenderer levelRenderer, float partialTick){
        MAGIC_SQUARE_BUFFER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        AURA_BUFFER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        BACKGROUND_WARP_EFFECT_DEPTH_BUFFER.begin(VertexFormat.Mode.QUADS, ModVertexFormats.POSITION_NORMAL);
        BACKGROUND_WARP_EFFECT_BUFFER.begin(VertexFormat.Mode.QUADS, ModVertexFormats.SPELLCARD_AURA_VERTEXTFORMAT);
        //BACKGROUND_WARP_EFFECT_BUFFER.color(0,0,0,255);
        //BACKGROUND_WARP_EFFECT_BUFFER.clear();
    }

    public static void afterRenderEntities(LevelRenderer levelRenderer, float partialTick){
        RenderType renderType = RenderTypes.RENDER_TYPE_SPELLCARD_AURA.apply(
                new RenderTypes.RENDER_TYPE_2D_DANMAKU_CONTEXT(SPELLCARD_MAGIC_SQUARE.getTextureLocation(), THBlendMode.getBlendMode(Blend.add))
        );
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        renderType.setupRenderState();
        RenderSystem.setShaderTexture(0, spellCardAura.getTextureLocation());
        RenderSystem.enableCull();
        RenderUtil.drawAndClose(AURA_BUFFER.end());
        renderType.clearRenderState();

        renderType.setupRenderState();
        RenderSystem.enableCull();
        RenderUtil.drawAndClose(MAGIC_SQUARE_BUFFER.end());
        renderType.clearRenderState();
    }

    public static void afterRenderLevel(LevelRenderer levelRenderer, float partialTick){
        //RenderEvents.ModelViewMatrix = new Matrix4f(RenderSystem.getModelViewMatrix());
        //RenderEvents.ProjectionMatrix = new Matrix4f(RenderSystem.getProjectionMatrix());
        if(ShaderLoader.BACKGROUND_WARP_EFFECT == null){
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        RenderTarget target = mc.getMainRenderTarget();
        int[] window = new int[]{target.width, target.height};
        MyRenderTargets.SPELLCARD_AURA_TARGET.copyDepthFrom(target);

        MyRenderTargets.SPELLCARD_AURA_TARGET.clear(false);
        MyRenderTargets.AURA_DEPTH_BUFFER_TARGET.clear(false);

        MyRenderTargets.SPELLCARD_AURA_TARGET.copyDepthFrom(target);
        RenderType renderType = RenderTypes.DEBUG_NORMAL_DEPTH;
        renderType.setupRenderState();

        NORMAL_MAP_SHADER.apply();
        MyRenderTargets.AURA_DEPTH_BUFFER_TARGET.bindWrite(true);
        RenderUtil.drawAndClose(BACKGROUND_WARP_EFFECT_DEPTH_BUFFER.end());
        MyRenderTargets.AURA_DEPTH_BUFFER_TARGET.unbindWrite();
        renderType.clearRenderState();

        RenderType bg_warp_ef_rt = RenderTypes.RENDER_TYPE_BACKGROUND_WARP_EFFECT;
        bg_warp_ef_rt.setupRenderState();
        RenderSystem.disableCull();
        //Matrix4f modelViewMat = new Matrix4f(RenderSystem.getModelViewMatrix());
        //RenderSystem.getModelViewMatrix().set(RenderEvents.ModelViewMatrix);
        RenderSystem.disableDepthTest();
        MyRenderTargets.SPELLCARD_AURA_TARGET.bindWrite(true);
        ShaderLoader.BACKGROUND_WARP_EFFECT.setSampler("AuraDepthBuffer", MyRenderTargets.AURA_DEPTH_BUFFER_TARGET.getDepthTextureId());
        ShaderLoader.BACKGROUND_WARP_EFFECT.setSampler("DepthBuffer", Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
        RenderUtil.drawAndClose(BACKGROUND_WARP_EFFECT_BUFFER.end());
        MyRenderTargets.SPELLCARD_AURA_TARGET.unbindWrite();
        bg_warp_ef_rt.clearRenderState();
        target.bindWrite(false);
        GlStateManager._enableBlend();
        //RenderSystem.getModelViewMatrix().set(modelViewMat);
        MyRenderTargets.SPELLCARD_AURA_TARGET.blitToScreen(window[0],window[1],false);
        target.bindWrite(true);
    }
}
