package com.adrian.thDanmakuCraft.client.renderer.danmaku;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.AbstractTHObjectRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.THObjectRendererProvider;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.THObjectRenderers;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.adrian.thDanmakuCraft.world.danmaku.THObjectContainer;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObjectType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;

import java.util.*;

public class THObjectContainerRenderer {

    private static final RenderTarget MAIN_RENDER_TARGET = Minecraft.getInstance().getMainRenderTarget();
    //private static final RenderTarget DEPTH_BUFFER = new TextureTarget(MAIN_RENDER_TARGET.width,MAIN_RENDER_TARGET.height,true,true);
    private static final Map<THObjectType<?>, AbstractTHObjectRenderer<?>> THOBJECT_RENDERERS = THObjectRenderers.createEntityRenderers(new THObjectRendererProvider.Context());

    public static RenderTarget getRenderTarget(){
        return MyRenderTargets.TEST_RENDER_TARGET;
    }

    public static void render(EntityRenderDispatcher entityRenderDispatcher, Frustum frustum, THObjectContainer container, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource bufferSource, int combinedOverlay) {
        renderTHObjects(entityRenderDispatcher, frustum, container.getObjectManager().getTHObjectsForRender(), partialTicks, poseStack, bufferSource, combinedOverlay);
    }

    private static boolean useShaderTransparency(){
        return Minecraft.useShaderTransparency();
    }

    private static boolean shouldApplyEffect(){
        return false;
    };

    private static final Map<RenderType,LegacyBufferBuilder> buffers = new HashMap<>();
    /** 每幀重用的批次表（key = RenderType，value = 該批次的物件清單）。 */
    private static final Map<RenderType, List<THObject>> BATCHES = new HashMap<>();
    private static final LegacyBufferBuilder HIT_BOX_BUFFER = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder BUFFER_2 = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder ELLIPSOID_TEST_BUFFER = new LegacyBufferBuilder(4096);
    public static final LegacyBufferBuilder HIT_BOX_BUFFER_2 = new LegacyBufferBuilder(4096);

    private static LegacyBufferBuilder getBuffer(RenderType renderType){
        if (buffers.containsKey(renderType)){
            return buffers.get(renderType);
        }
        return buffers.computeIfAbsent(renderType, (key) -> {
            LegacyBufferBuilder builder = new LegacyBufferBuilder(899+buffers.size());
            builder.begin(renderType.mode(), renderType.format());
            return builder;
        });
    }
    public static void renderTHObjects(EntityRenderDispatcher entityRenderDispatcher, Frustum frustum, List<THObject> objectList, float partialTicks, @NotNull PoseStack poseStack, @NotNull MultiBufferSource bufferSource, int combinedOverlay){
        final Vec3 cameraPosition = entityRenderDispatcher.camera.getPosition();
        final double camX = cameraPosition.x;
        final double camY = cameraPosition.y;
        final double camZ = cameraPosition.z;

        //final RenderTarget mainRenderTarget = THObjectContainerRenderer.MAIN_RENDER_TARGET;
        final ShaderInstance shader = ShaderLoader.DANMAKU_DEPTH_OUTLINE_SHADER;
        if(shader != null) {
            //DEPTH_BUFFER.clear(true);
            //MyRenderTargets.DEPTH_BUFFER.copyDepthFrom(mainRenderTarget);
            shader.setSampler("DepthBuffer", MyRenderTargets.DEPTH_BUFFER.getDepthTextureId());
            //ShaderLoader.DANMAKU_DEPTH_OUTLINE_SHADER.setSampler("DepthBuffer", mainRenderTarget.getDepthTextureId());
            //shader.setSampler("ScreenBuffer", mainRenderTarget.getColorTextureId());
            //mainRenderTarget.bindWrite(true);
        }

        RenderSystem.enableBlend();
        if (!objectList.isEmpty()) {
            boolean shouldRenderHitBox = entityRenderDispatcher.shouldRenderHitBoxes();
            ELLIPSOID_TEST_BUFFER.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
            HIT_BOX_BUFFER_2.begin(VertexFormat.Mode.QUADS, ModVertexFormats.TEST_ELLIPSOID_VERTEXTFORMAT);
            RenderType renderTypeLines = RenderType.lines();
            ///Batching：重用同一個 map / 每個 RenderType 的 list（每幀只 clear）
            for (List<THObject> cached : BATCHES.values()) {
                cached.clear();
            }
            final Map<RenderType, List<THObject>> map = BATCHES;
            for (THObject object : objectList) {
                RenderType renderType = THObjectContainerRenderer.getTHObjectRenderer(object).getRenderType(object);
                List<THObject> bucket = map.computeIfAbsent(renderType, k -> new ArrayList<>());
                bucket.add(object);
            }
            for (Map.Entry<RenderType, List<THObject>> entry : map.entrySet()) {
                var renderType = entry.getKey();
                var list = entry.getValue();
                List<THObject> sortedList = sortObjectsByDist(list, cameraPosition);
                LegacyBufferBuilder builder = LegacyBufferBuilder.threadBuilder();
                VertexBuilder b = new VertexBuilder(builder);
                builder.begin(renderType.mode(), renderType.format());
                BUFFER_2.begin(renderType.mode(), renderType.format());
                for (THObject object : sortedList) {
                    if (object != null) {
                        AbstractTHObjectRenderer<THObject> renderer = THObjectContainerRenderer.getTHObjectRenderer(object);
                        if (renderer.shouldRender(object, frustum, camX, camY, camZ)) {
                            poseStack.pushPose();
                            Vec3 objectPos = object.getOffsetPosition(partialTicks);
                            poseStack.translate(objectPos.x() - camX, objectPos.y() - camY, objectPos.z() - camZ);
                            //渲染THObject
                            renderer.render(object, objectPos, partialTicks, poseStack, b);
                            //渲染碰撞箱
                            if (shouldRenderHitBox && object.collision)
                                renderer.renderHitBox(object, objectPos, cameraPosition,partialTicks);
                            poseStack.popPose();
                        }
                    }
                }
                // 空的批次（整批被剔除、或 BUFFER_2 沒人寫）就不必建立 MeshData / 發 draw call
                boolean hasBuffer2 = BUFFER_2.vertexCount() > 0;
                boolean hasMain = builder.vertexCount() > 0;
                if (hasBuffer2 || hasMain) {
                    renderType.setupRenderState();
                    if (hasBuffer2) {
                        RenderUtil.drawAndClose(BUFFER_2.end());
                    }
                    if (hasMain) {
                        RenderUtil.drawAndClose(builder.end());
                    }
                    renderType.clearRenderState();
                } else {
                    // 仍要重置緩衝，否則下一批會沿用舊資料
                    RenderUtil.close(BUFFER_2.end());
                    RenderUtil.close(builder.end());
                }
            }
            RenderTypes.TEST_ELLIPSOID.setupRenderState();
            // 畫 ellipsoid 前，把 modelview 換成「用相機參數組出來的矩陣」，
            // 確保 shader 拿到的 ModelViewMat 跟建 quad 時用的完全一致。
            Matrix4f previousModelView = new Matrix4f(RenderSystem.getModelViewMatrix());
            RenderSystem.getModelViewMatrix().set(RayCastingHelper.cameraModelView());
            MyRenderTargets.HIT_BOX_TARGET.bindWrite(true);
            RenderUtil.drawAndClose(HIT_BOX_BUFFER_2.end());
            MyRenderTargets.DANMAKU_RENDER_TARGET.bindWrite(true);
            RenderUtil.drawAndClose(ELLIPSOID_TEST_BUFFER.end());
            RenderSystem.getModelViewMatrix().set(previousModelView);
            RenderTypes.TEST_ELLIPSOID.clearRenderState();
            // 不清 map：list 留給下一幀重用（上一層已 clear）

        }

        RenderSystem.blendEquation(32774);
        //RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    public static List<THObject> sortObjectsByDist(List<THObject> list, Vec3 cam){
        if (list == null || list.size() <= 1) {
            return list;
        }

        try {
            // 原本比較器每次比較都呼叫 getPosition()（各配置一個 Vec3），
            // 5000 顆彈幕一趟排序會產生十幾萬個短命 Vec3。這裡直接算平方距離。
            list.sort((o1, o2) -> {
                if (o1 == null || o2 == null) {
                    return 0;
                }
                return Double.compare(distanceSqr(o2, cam), distanceSqr(o1, cam));
            });
        }catch (Exception e){
            THDanmakuCraftMod.LOGGER.error(e.toString());
        }
        return list;
    }

    private static double distanceSqr(THObject object, Vec3 cam) {
        double dx = object.getX() - cam.x;
        double dy = object.getY() - cam.y;
        double dz = object.getZ() - cam.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public static void renderContainerBound(THObjectContainer container, PoseStack poseStack, VertexConsumer vertexConsumer) {
        AABB aabb = container.getContainerBound().move(container.getPosition().reverse());
        LevelRenderer.renderLineBox(poseStack, vertexConsumer, aabb, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    public static <T extends THObject> AbstractTHObjectRenderer<T> getTHObjectRenderer(@NotNull T object) {
        return (AbstractTHObjectRenderer<T>) THOBJECT_RENDERERS.get(object.getType());
    }
}
