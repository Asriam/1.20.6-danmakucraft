package com.adrian.thDanmakuCraft.client.renderer;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.THObjectContainerRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser.curvy_laser.CurvyLaserDataBuffer;
import com.adrian.thDanmakuCraft.client.renderer.entity.EntityTHSpellCardRenderer;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.Blend;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.adrian.thDanmakuCraft.world.entity.EntityTHObjectContainer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.apache.commons.compress.utils.Lists;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@EventBusSubscriber(modid = THDanmakuCraftMod.MOD_ID,/* bus = EventBusSubscriber.Bus.GAME,*/ value = Dist.CLIENT)
public class RenderEvents {
    private static final Map<String, RenderLevelStageTask> renderLevelStageTasks = new HashMap<>();
    public static int renderTickCount = 0;
    private static final Minecraft minecraft = Minecraft.getInstance();
    public static int RenderTicks = 0;

    public static Matrix4f ModelViewMat = new Matrix4f();
    public static Matrix4f ProMat = new Matrix4f();
    @SubscribeEvent
    public static void renderLevelStage(RenderLevelStageEvent event) {
        //Matrix4f pose = event.getPoseStack();
        PoseStack poseStack = new PoseStack();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (RenderLevelStageTask renderHelper: renderLevelStageTasks.values()){
            if (event.getStage() == renderHelper.stage){
                renderHelper.render(poseStack,partialTick);
            }
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES
                && !mixinApplied) {
            // 備援：mixin 沒生效時，改用 Forge 事件把彈幕畫出來（否則完全看不到彈幕）
            if (!fallbackLogged) {
                fallbackLogged = true;
                THDanmakuCraftMod.LOGGER.warn("[thdanmakucraft] mixin NOT applied -> fallback render via RenderLevelStageEvent");
            }
            beforeRenderEntities(event.getLevelRenderer(), partialTick);
            afterRenderEntities(event.getLevelRenderer(), partialTick);
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
                RenderSystem.getModelViewMatrix().set(ModelViewMat);
                EntityTHSpellCardRenderer.magicSquareBufferEnd();
                EntityTHSpellCardRenderer.afterRenderLevel(event.getLevelRenderer(), partialTick);
                RenderSystem.getModelViewMatrix().set(modelView);
            Window window = Minecraft.getInstance().getWindow();
            GlStateManager._enableBlend();
            THBlendMode.getBlendMode(Blend.add).apply();
            blitToScreenGlow(MyRenderTargets.DANMAKU_RENDER_TARGET, window.getWidth(), window.getHeight());
            glowEffect(MyRenderTargets.BROOM_EFFECT_TARGET, window.getWidth(),window.getHeight(), new Color(255,70,60,255), 1.6f ,0.6f);
            glowEffect(MyRenderTargets.BROOM_RING_TARGET, window.getWidth(),window.getHeight(), new Color(255,70,60,255), 1.6f ,0.4f);
            //glowEffect(MyRenderTargets.THUNDER_LASER_TARGET, window.getWidth(),window.getHeight(), new Color(255,70,60,255), 1.6f ,0.6f);
            if(minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes())
                blitToScreen(MyRenderTargets.HIT_BOX_TARGET, window.getWidth(),window.getHeight());
            RenderSystem.defaultBlendFunc();
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER){
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            MyRenderTargets.DEPTH_BUFFER_TARGET.copyDepthFrom(target);
            target.bindWrite(false);
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER){
            afterRenderWeather(event.getLevelRenderer(),partialTick);
        }
    }

    private static boolean mixinFiredLogged = false;
    /** Iris 開啟 shader pack 時，把 blit 延到 AFTER_LEVEL（否則會被 Iris 的 composite 蓋掉）。 */
    //private static boolean irisBlitPending = false;
    /** Iris：spellcard aura / magic square 也延到 AFTER_LEVEL。 */
    //private static boolean irisPending = false;
    private static boolean fallbackLogged = false;
    /** 只有 mixin 呼叫進來時才會設為 true（備援路徑不會動它）。 */
    public static volatile boolean mixinApplied = false;

    /** mixin 注入後實際呼叫的入口（設定 mixinApplied 後再交給一般流程）。 */
    public static void mixinBeforeRenderEntities(LevelRenderer levelRenderer, float partialTick) {
        mixinApplied = true;
        beforeRenderEntities(levelRenderer, partialTick);

        CurvyLaserDataBuffer.encodeBuffer(CurvyLaserDataBuffer.ALL_LASER_NODE, partialTick);
        CurvyLaserDataBuffer.ALL_LASER_NODE.clear();
    }

    public static void clearRenderTarget(RenderTarget renderTarget, RenderTarget mainRenderTarget) {
        renderTarget.setClearColor(0.0f,0.0f,0.0f,0.0f);
        renderTarget.clear(true);
        renderTarget.copyDepthFrom(mainRenderTarget);
    }

    public static void beforeRenderEntities(LevelRenderer levelRenderer, float partialTick){
        PoseStack poseStack = new PoseStack();
        List<THObject> objects = Lists.newArrayList();
        if (minecraft.level != null) {
            for(Entity entity : minecraft.level.entitiesForRendering()){
                if (entity instanceof EntityTHObjectContainer container){
                    objects.addAll(container.getContainer().getObjectManager().getTHObjects());
                }
            }
        }
        if (!mixinFiredLogged) {
            mixinFiredLogged = true;
            THDanmakuCraftMod.LOGGER.info("[thdanmakucraft] render callbacks fired, objects = {}",
                    objects.size());
        }
        poseStack.pushPose();
        final RenderTarget mainRenderTarget = Minecraft.getInstance().getMainRenderTarget();
        MyRenderTargets.DEPTH_BUFFER.copyDepthFrom(mainRenderTarget);
        clearRenderTarget(MyRenderTargets.DANMAKU_RENDER_TARGET,mainRenderTarget);
        clearRenderTarget(MyRenderTargets.BROOM_EFFECT_TARGET,mainRenderTarget);
        clearRenderTarget(MyRenderTargets.BROOM_RING_TARGET,mainRenderTarget);
        //clearRenderTarget(MyRenderTargets.THUNDER_LASER_TARGET,mainRenderTarget);

        if(minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            clearRenderTarget(MyRenderTargets.HIT_BOX_TARGET,mainRenderTarget);
        }
        MyRenderTargets.DANMAKU_RENDER_TARGET.bindWrite(true);
        if (ShaderLoader.DANMAKU_RAY_CASTING_SHADER != null) {
            THObjectContainerRenderer.renderTHObjects(
                    minecraft.getEntityRenderDispatcher(),
                    levelRenderer.getFrustum(),
                    objects,
                    minecraft.level.tickRateManager().isFrozen() ? 1.0f : partialTick,
                    poseStack,
                    minecraft.renderBuffers().bufferSource(),
                    1);
        }
        poseStack.popPose();
        MyRenderTargets.DANMAKU_RENDER_TARGET.unbindWrite();
        mainRenderTarget.bindWrite(true);
        EntityTHSpellCardRenderer.magicSquareBufferBegin();
    }

    public static void afterRenderEntities(LevelRenderer levelRenderer, float partialTick){
        ModelViewMat = new Matrix4f(RenderSystem.getModelViewMatrix());
        ProMat = new Matrix4f(RenderSystem.getProjectionMatrix());
    }

    /** 畫一個全螢幕 quad（BLIT_SCREEN 格式）。 */
    public static void drawFullscreen() {
        BufferBuilder builder = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLIT_SCREEN);
        builder.addVertex(0.0F, 0.0F, 0.0F);
        builder.addVertex(1.0F, 0.0F, 0.0F);
        builder.addVertex(1.0F, 1.0F, 0.0F);
        builder.addVertex(0.0F, 1.0F, 0.0F);
        BufferUploader.draw(builder.buildOrThrow());
    }

    /** 帶真實 bloom 的 blit：bright pass → 水平/垂直 Gaussian blur → 合成。 */
    public static void glowEffect(RenderTarget target, int width, int height,
                                  Color color, float strength, float threshold) {
        ShaderInstance glow = ShaderLoader.THUNDER_LASER_GLOW_SHADER;
        if (glow == null) {
            blitToScreen(target, width, height);
            return;
        }

        RenderSystem.assertOnRenderThread();
        GlStateManager._colorMask(true, true, true, false);
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._viewport(0, 0, width, height);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        glow.setSampler("screen_tex", target.getColorTextureId());
        glow.safeGetUniform("glow_color").setSafe(color.r/255.f,color.g/255.f,color.b/255.f,color.a/255.f);
        glow.safeGetUniform("glow_strength").set(strength);
        glow.safeGetUniform("glow_door").set(threshold);
        //RenderSystem.setShader(() -> glow);
        glow.apply();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        drawFullscreen();
        glow.clear();
        RenderSystem.defaultBlendFunc();
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
    }

    /** 帶真實 bloom 的 blit：bright pass → 水平/垂直 Gaussian blur → 合成。 */
    public static void blitToScreenGlow(RenderTarget target, int width, int height) {
        ShaderInstance glow = ShaderLoader.BLIT_SCREEN_GLOW_SHADER;
        if (glow == null) {
            blitToScreen(target, width, height);
            return;
        }

        RenderSystem.assertOnRenderThread();
        GlStateManager._colorMask(true, true, true, false);
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._viewport(0, 0, width, height);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        glow.setSampler("DiffuseSampler", target.getColorTextureId());
        glow.setSampler("DiffuseDepth", target.getDepthTextureId());
        glow.setSampler("SceneDepth", Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
        glow.safeGetUniform("ProjMat").set(RenderSystem.getProjectionMatrix());
        //RenderSystem.setShader(() -> glow);
        glow.apply();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        drawFullscreen();
        glow.clear();
        RenderSystem.defaultBlendFunc();
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
    }

    public static void blitToScreen(RenderTarget target,int width, int height) {
        RenderSystem.assertOnRenderThread();
        GlStateManager._colorMask(true, true, true, false);
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._viewport(0, 0, width, height);
        final RenderTarget mainRenderTarget = Minecraft.getInstance().getMainRenderTarget();
        //MyRenderTargets.DANMAKU_RENDER_TARGET.copyDepthFrom(mainRenderTarget);
        ShaderInstance shaderinstance = Objects.requireNonNull(ShaderLoader.BLITE_SCREEN_SHADER, "Blit shader not loaded");
        shaderinstance.setSampler("DiffuseSampler", target.getColorTextureId());
        shaderinstance.setSampler("DiffuseDepth", target.getDepthTextureId());
        shaderinstance.setSampler("SceneSampler", mainRenderTarget.getColorTextureId());
        shaderinstance.setSampler("SceneDepth", mainRenderTarget.getDepthTextureId());
        shaderinstance.apply();
        drawFullscreen();
        shaderinstance.clear();
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
    }

    public static void afterRenderWeather(LevelRenderer levelRenderer, float partialTick){
    }

    public static void afterRenderLevel(LevelRenderer levelRenderer, float partialTick){
        //RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
    }



    public static void registerRenderLevelStageTask(String name, RenderLevelStageEvent.Stage stage, RenderTask renderHelper){
        renderLevelStageTasks.computeIfAbsent(name, k -> new RenderLevelStageTask(stage, renderHelper));
    }

    public static void clearRenderLevelStage(String name){
        renderLevelStageTasks.remove(name);
    }

    public static void clearAllRenderLevelStage(){
        renderLevelStageTasks.clear();
    }

    static class RenderLevelStageTask {
        RenderLevelStageEvent.Stage stage;
        RenderTask renderTask;

        RenderLevelStageTask(RenderLevelStageEvent.Stage stage, RenderTask renderHelper){
            this.stage = stage;
            this.renderTask = renderHelper;
        }

        public void render(PoseStack poseStack,float partialTick){
            renderTask.render(poseStack,partialTick);
        }
    }

    public interface RenderTask {

        void render(PoseStack poseStack,float partialTick);
    }

    @SubscribeEvent
    public static void renderTickPre(RenderFrameEvent.Pre event) {
        //RenderUtil.quadList.clear();
    }

    @SubscribeEvent
    public static void renderTickPost(RenderFrameEvent.Post event) {
        //THDanmakuCraftCore.LOGGER.info("Quads mount:" + RenderUtil.quadList.size());
        renderTickCount++;
    }

    @SubscribeEvent
    public static void playerRenderTick(RenderPlayerEvent.Post event) {
        Entity player = event.getEntity();
    }

}
