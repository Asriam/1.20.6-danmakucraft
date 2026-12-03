package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser;

import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.bullet.THBulletRenderers;
import com.adrian.thDanmakuCraft.client.renderer.raycasting.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.THObjectContainerRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.AbstractTHObjectRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.THObjectRendererProvider;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;

@OnlyIn(value = Dist.CLIENT)
public class THCurvyLaserRenderer extends AbstractTHObjectRenderer<THCurvyLaser> {

    public THCurvyLaserRenderer(THObjectRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(THCurvyLaser laser, Vec3 laserPos, float partialTicks, PoseStack poseStack, VertexBuilder builder) {
        if (laser.color.a <= 0) {
            return;
        }

        poseStack.pushPose();
        Color indexColor = laser.getLaserColor();
        Color laserColor = THObject.Color(
                laser.color.r * indexColor.r / 255,
                laser.color.g * indexColor.g / 255,
                laser.color.b * indexColor.b / 255,
                (int) (laser.color.a * 0.7f)
        );
        Color coreColor = laser.color;
        //VertexBuilder builder = new VertexBuilder(vertexConsumer);
        float width = laser.getOffsetWidth(partialTicks);
        for (var NodeList : laser.getPiecewiseNodeList()) {
            renderCurvedLaser(builder, NodeList, width / 2.0f, laserColor, coreColor, partialTicks, 1.0f, 0.9f);
        }
        float offSetTimer = laser.getTimer() + partialTicks;
        int duration = laser.getNodeCount();
        if(laser.spawnAnimation && offSetTimer < duration*1.1f){
            float _scale = width * 1.2f * circle(offSetTimer/duration,1.1f);
            Vector3f rotation = new Vector3f();
            Vector3f scale = new Vector3f(_scale);
            Vec3 camPos = this.getRenderDispatcher().camera.getPosition();
            Vector3f center = laser.getPrePosition().subtract(camPos).toVector3f();
            RayCastingHelper.renderEllipsoid(builder, center, rotation, scale, laserColor, coreColor, new Vector4f(0.5f, 2.0f, 0.0f, 2.0f));
        }
        //this.renderCurvedLaser(renderer,laserPos,bufferSource.getBuffer(THRenderType.TEST_RENDER_TYPE),poseStack,this.nodeManager.getNodes(),this.width,this.width*0.5f,edge, 1, color, coreColor,partialTicks,combinedOverlay,1.0f,0.95f);
        poseStack.popPose();

        //THDanmakuCraftMod.LOGGER.info("Hi");
    }

    //private static final LegacyBufferBuilder CURVY_QUAD = new LegacyBufferBuilder(1024);
    //private static long debugLastLog = 0L;
    public void renderCurvedLaser(VertexBuilder builder,
                                  List<THCurvyLaser.NodeManager.LaserNode> nodeList, float width,
                                  Color laserColor, Color coreColor, float partialTicks,
                                  float laserLength, float coreLength) {
        if (nodeList.size() < 2) {
            return;
        }

        VertexBuilder builder2 = new VertexBuilder(THObjectContainerRenderer.BUFFER_2);

        Vec3 camPos = this.getRenderDispatcher().camera.getPosition();
        //VertexBuilder builder = new VertexBuilder(vertexConsumer);
        float totalLength = THCurvyLaser.getTotalLength(nodeList);

        int nodeListSize = nodeList.size();
        for (int i = 0; i + 1 < nodeListSize; i++) {
            THCurvyLaser.NodeManager.LaserNode n1 = nodeList.get(i);
            THCurvyLaser.NodeManager.LaserNode n2 = nodeList.get(i + 1);

            float n1Width = n1.getWidth() < 0.0f ? width  : n1.getWidth();
            float n2Width = n2.getWidth() < 0.0f ? width  : n2.getWidth();

            if (!n1.isValid() || !n2.isValid()) {
                continue;
            }

            Vec3 p1 = n1.getOffsetPosition(partialTicks);
            Vec3 p2 = n2.getOffsetPosition(partialTicks);

            float t1 = (float) i / nodeList.size();
            float t2 = (float) (i + 1) / nodeList.size();
            /*float w1 = circle(t1, laserLength) * n1Width;
            float w2 = circle(t2, laserLength) * n2Width;
            float c1 = circle(t1, coreLength) * n1Width * 0.5f;
            float c2 = circle(t2, coreLength) * n2Width * 0.5f;*/
            float w1 = n1Width;
            float w2 = n2Width;
            float c1 = n1Width * 0.5f;
            float c2 = n2Width * 0.5f;

            float w = Math.max((w1 + w2) * 0.5f, 1.0e-3f);

            // 線段頭尾（相機相對座標）
            Vector3f head = new Vector3f((float) (p1.x - camPos.x), (float) (p1.y - camPos.y), (float) (p1.z - camPos.z));
            Vector3f tail = new Vector3f((float) (p2.x - camPos.x), (float) (p2.y - camPos.y), (float) (p2.z - camPos.z));

            Vec2 ang = THObject.VectorAngleToRadAngle(p1.vectorTo(p2));
            Vector3f segRot = new Vector3f(-ang.x, ang.y, 0.0f);

            float segLen = Math.max((float) p1.distanceTo(p2), 1.0e-3f);
            float halfLen = segLen * 0.5f;

            float a1 = (float) i /nodeListSize;
            float a2 = (float) (i+1) /nodeListSize;

            // 用貼著線段的細長 quad（renderShapeCapsule），而不是 1.6*max 的正方形：
            // 雷射一多，正方形 quad 的空白像素會讓 ray casting 的填充率爆掉。
            RayCastingHelper.renderShapeCapsule(
                    builder,
                    head, tail, w,
                    segRot,
                    new Vector3f(w, w, halfLen), laserColor, coreColor,
                    new Vector4f(a1, a2, 0.0f + nodeListSize, 1.0f), RayCastingHelper.Shape.CurvyLaser);
            float cw = (c1 + c2) * 0.5f;
            if (cw > 1.0e-3f) {
                RayCastingHelper.renderShapeCapsule(
                        builder2,
                        head, tail, cw,
                        segRot,
                        new Vector3f(cw, cw, halfLen), coreColor, coreColor,
                        new Vector4f(a1, a2, 0.0f + nodeListSize, 1.0f), RayCastingHelper.Shape.CurvyLaser);
            }
        }
    }

    static float circle(float x, float width) {
        float num = (x / width * 2 - 1 / width);
        return Mth.sqrt(1 - num * num);
    }

    @Override
    public RenderType getRenderType(THCurvyLaser laser){
        // 改用 ray casting（ellipsoid 格式），跟直線雷射用同一個 render type
        return RenderTypes.TEST_ELLIPSOID;
        //return THBulletRenderers.getBullet2DRenderer().getTestRenderType(laser);
    }

    @Override
    public boolean shouldRender(THCurvyLaser object, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void renderHitBox(THCurvyLaser laser, Vec3 objectPos, Vec3 camPos, float partialTicks){
        //renderTHCurvedLaserHitBoxes(laser, objectPos, partialTicks, this.getFrustum());
    }

    static void renderTHCurvedLaserHitBoxes(THCurvyLaser laser, Vec3 laserPos, PoseStack poseStack, VertexConsumer vertexConsumer, float partialTicks, Frustum frustum){
        /*List<THCurvyLaser.NodeManager.LaserNode> nodes = laser.nodeManager.getAllNodes();
        for(THCurvyLaser.NodeManager.LaserNode node: nodes){
            Vec3 pos = node.getPosition();
            AABB aabb = node.getBoundingBoxForCulling().inflate(0.5D);
            if (aabb.hasNaN() || aabb.getSize() == 0.0D) {
                aabb = new AABB(pos.x() - 2.0D, pos.y() - 2.0D, pos.z() - 2.0D, pos.x() + 2.0D, pos.y() + 2.0D, pos.z() + 2.0D);
            }

            if (node.isValid() && frustum.isVisible(aabb)) {
                poseStack.pushPose();
                AABB aabb2 = node.getBoundingBox().move(-pos.x(), -pos.y(), -pos.z());
                Vec3 offsetPos = laserPos.vectorTo(node.getOffsetPosition(partialTicks));
                poseStack.translate(offsetPos.x(), offsetPos.y(), offsetPos.z());
                LevelRenderer.renderLineBox(poseStack, vertexConsumer, aabb2, 0.0F, 1.0F, 1.0F, 1.0F);
                poseStack.popPose();
            }
        }*/
    }
}
