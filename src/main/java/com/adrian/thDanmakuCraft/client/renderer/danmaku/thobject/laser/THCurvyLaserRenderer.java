package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser;

import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.THObjectContainerRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.AbstractTHObjectRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.THObjectRendererProvider;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.util.ConstantUtil;
import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THCurvyLaser;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.mojang.blaze3d.shaders.AbstractUniform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.adrian.thDanmakuCraft.client.renderer.shader.ModUniform;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.client.renderer.type.ModVertexFormats;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Vector2f;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.apache.commons.compress.utils.Lists;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;

@OnlyIn(value = Dist.CLIENT)
public class THCurvyLaserRenderer extends AbstractTHObjectRenderer<THCurvyLaser> {

    public THCurvyLaserRenderer(THObjectRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(THCurvyLaser laser, Vec3 laserPos, float partialTicks, PoseStack poseStack, VertexConsumer vertexConsumer) {
        if (laser.color.a <= 0) {
            return;
        }

        poseStack.pushPose();
        int edge = 4;
        Color indexColor = laser.getLaserColor();
        Color laserColor = THObject.Color(
                laser.color.r * indexColor.r / 255,
                laser.color.g * indexColor.g / 255,
                laser.color.b * indexColor.b / 255,
                (int) (laser.color.a * 0.7f)
        );
        Color coreColor = laser.color;
        var nodes0 = laser.nodeManager.getAllNodes();
        float width = laser.getOffsetWidth(partialTicks);

        List<List<THCurvyLaser.NodeManager.LaserNode>> piecewisedNodeList = Lists.newArrayList();
        List<THCurvyLaser.NodeManager.LaserNode> nodeList = Lists.newArrayList();
        for (THCurvyLaser.NodeManager.LaserNode node : nodes0) {
            if (node.isValid()) {
                nodeList.add(node);
            } else {
                List<THCurvyLaser.NodeManager.LaserNode> nodes = Lists.newArrayList();
                nodes.addAll(nodeList);
                piecewisedNodeList.add(nodes);
                nodeList = Lists.newArrayList();
            }
        }
        piecewisedNodeList.add(nodeList);
        for (List<THCurvyLaser.NodeManager.LaserNode> NodeList : piecewisedNodeList) {
            renderCurvedLaser(laserPos, vertexConsumer, poseStack, NodeList, width / 2.0f, width / 2.0f * 0.5f,
                    6, laser.getRenderCull(), laserColor, coreColor, partialTicks, 1.0f, 0.883334f);
        }
        //this.renderCurvedLaser(renderer,laserPos,bufferSource.getBuffer(THRenderType.TEST_RENDER_TYPE),poseStack,this.nodeManager.getNodes(),this.width,this.width*0.5f,edge, 1, color, coreColor,partialTicks,combinedOverlay,1.0f,0.95f);
        poseStack.popPose();

        //THDanmakuCraftMod.LOGGER.info("Hi");
    }

    private static final LegacyBufferBuilder CURVY_QUAD = new LegacyBufferBuilder(1024);
    private static long debugLastLog = 0L;

    /** 只畫一個 quad，把節點座標當 uniform 傳進 shader，讓 SDF 沿著折線扭曲。 */
    /** 第一版 ray casting：每一小段都是一個 ellipsoid capsule（外層 + 核心），批次進 ellipsoid buffer。 */
    public void renderCurvedLaser(Vec3 laserPos, VertexConsumer vertexConsumer, PoseStack poseStack,
                                 List<THCurvyLaser.NodeManager.LaserNode> nodeList, float width, float coreWidth,
                                 int edge, int cull, Color laserColor, Color coreColor, float partialTicks,
                                 float laserLength, float coreLength) {
        if (nodeList.size() < 2) {
            return;
        }

        Vec3 camPos = this.getRenderDispatcher().camera.getPosition();
        VertexBuilder builder = new VertexBuilder(vertexConsumer);

        for (int i = 0; i + 1 < nodeList.size(); i++) {
            THCurvyLaser.NodeManager.LaserNode n1 = nodeList.get(i);
            THCurvyLaser.NodeManager.LaserNode n2 = nodeList.get(i + 1);
            if (!n1.isValid() || !n2.isValid()) {
                continue;
            }

            Vec3 p1 = n1.getOffsetPosition(partialTicks);
            Vec3 p2 = n2.getOffsetPosition(partialTicks);

            float t1 = (float) i / nodeList.size();
            float t2 = (float) (i + 1) / nodeList.size();
            float w1 = circle(t1, laserLength) * width;
            float w2 = circle(t2, laserLength) * width;
            float c1 = circle(t1, coreLength) * coreWidth;
            float c2 = circle(t2, coreLength) * coreWidth;

            Vector3f head = p1.subtract(camPos).toVector3f();
            Vector3f tail = p2.subtract(camPos).toVector3f();

            Vec2 ang = THObject.VectorAngleToRadAngle(p1.vectorTo(p2));
            Vector3f segRot = new Vector3f(-ang.x, ang.y, 0.0f);
            float halfLen = Math.max((float) p1.distanceTo(p2) , 1.0e-3f);

            float w = Math.max((w1 + w2) * 0.5f, 1.0e-3f);
            RayCastingHelper.renderEllipsoidForLaser(builder, head, tail, w * 2.0f, segRot,
                    new Vector3f(w, w, halfLen), laserColor, coreColor,
                    new Vector4f(0.0f, 1.0f, 0.3f, 1.0f));
            float cw = (c1 + c2) * 0.5f;
            if (cw > 1.0e-3f) {
                RayCastingHelper.renderEllipsoidForLaser(new VertexBuilder(THObjectContainerRenderer.BUFFER_2), head, tail, cw * 2.0f, segRot,
                        new Vector3f(cw, cw, halfLen), coreColor, coreColor,
                        new Vector4f(0.0f, 1.0f, 0.3f, 1.0f));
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
        //return RenderTypes.TEST_ELLIPSOID_2;
        return RenderTypes.TEST_ELLIPSOID_2;
    }

    @Override
    public boolean shouldRender(THCurvyLaser object, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void renderHitBox(THCurvyLaser laser, Vec3 objectPos, float partialTicks, PoseStack poseStack, VertexConsumer vertexConsumer){
        renderTHCurvedLaserHitBoxes(laser, objectPos, poseStack, vertexConsumer, partialTicks, this.getFrustum());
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
