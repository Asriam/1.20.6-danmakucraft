package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.bullet;

import com.adrian.thDanmakuCraft.client.renderer.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.THObjectContainerRenderer;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.util.ConstantUtil;
import com.adrian.thDanmakuCraft.util.IImage;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.Blend;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.bullet.THBullet;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.EnumMap;

@OnlyIn(Dist.CLIENT)
public class THBulletRenderers {

    private static final Vec2 HALF_UNIT = new Vec2(0.5f, 0.5f);

    public static void render2DBullet(THBulletRenderer renderer, THBullet bullet, PoseStack poseStack, VertexConsumer vertexConsumer, float partialTicks) {
        poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
        PoseStack.Pose pose = poseStack.last();
        IImage.Image image = bullet.getImage();

        Color color = bullet.getColor();
        Color bulletColor = bullet.getBulletColor();
        Vec2 uvStart = image.getUVStart();
        Vec2 uvEnd =   image.getUVEnd();
        Vec2 scale = HALF_UNIT;

        VertexBuilder builder = new VertexBuilder(vertexConsumer);
        builder.positionColorColorUV(pose.pose(), -scale.x, -scale.y, 0.0f, color, bulletColor, uvStart.x, uvEnd.y);
        builder.positionColorColorUV(pose.pose(), scale.x, -scale.y, 0.0f, color, bulletColor, uvStart.x, uvStart.y);
        builder.positionColorColorUV(pose.pose(), scale.x, scale.y, 0.0f, color, bulletColor, uvEnd.x, uvStart.y);
        builder.positionColorColorUV(pose.pose(), -scale.x, scale.y, 0.0f, color, bulletColor, uvEnd.x, uvEnd.y);
    }

    public static void render3DBullet(THBulletRenderer renderer, THBullet bullet, PoseStack poseStack, VertexConsumer vertexConsumer, THBulletRendererFactory factory, float partialTicks) {
        //Color indexColor = bullet.getBulletIndexColor().getColor();
        Color indexColor = bullet.getBulletColor();
        Color color = THObject.Color(
                (int) (bullet.color.r * ((float) indexColor.r / 255)),
                (int) (bullet.color.g * ((float)indexColor.g / 255)),
                (int) (bullet.color.b * ((float)indexColor.b / 255)),
                (int) (bullet.color.a * 0.6f)
        );
        Color coreColor = bullet.color;
        factory.render(renderer, renderer.getRenderDispatcher().camera.getPosition(), bullet, vertexConsumer, poseStack, partialTicks, color, coreColor);
    }

    public static abstract class BulletRenderer implements THBulletRendererFactory {
        public boolean shouldCull = true;
        protected static RenderType defaultRenderType = RenderTypes.TEST_RENDER_TYPE_FUNCTION.apply(new RenderTypes.TEST_RENDER_TYPE_FUNCTION_CONTEXT(THBlendMode.getBlendMode(Blend.add), true));

        public abstract void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor);

        public RenderType getRenderType(THBullet bullet) {
            return RenderTypes.TEST_RENDER_TYPE_FUNCTION.apply(new RenderTypes.TEST_RENDER_TYPE_FUNCTION_CONTEXT(THBlendMode.getBlendMode(bullet.getBlend()), this.shouldCull));
        }

        public RenderType getTestRenderType(THBullet bullet) {
            //return RenderTypes.TEST_ELLIPSOID;
            return RenderTypes.TEST_ELLIPSOID_FUNCTION.apply(new RenderTypes.TEST_RENDER_TYPE_FUNCTION_CONTEXT(THBlendMode.getBlendMode(bullet.getBlend()), this.shouldCull));
        }

        public static class bullet_2d extends BulletRenderer {
            bullet_2d() {
                this.shouldCull = true;
            }

            @Override
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                render2DBullet(renderer, bullet, poseStack, vertexconsumer, partialTicks);
            }

            public RenderType getRenderType(THBullet bullet) {
                return RenderTypes.RENDER_TYPE_2D_DANMAKU.apply(
                        new RenderTypes.RENDER_TYPE_2D_DANMAKU_CONTEXT(
                                bullet.getImage().getTextureLocation(),
                                THBlendMode.getBlendMode(bullet.getBlend()))
                );
            }
        }

        public static class arrow_big extends BulletRenderer {
            arrow_big() {
                this.shouldCull = true;
            }

            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                this.shouldCull = true;
                poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
                Vector3f scale = new Vector3f(0.4f, 0.8f, 0.4f);
                Vector3f coreScale = scale.mul(0.4f, 0.4f, 0.4f, new Vector3f());
                PoseStack.Pose posestack_pose = poseStack.last();
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                THBulletRenderer.BULLET_LEVEL_OF_DETAIL cull = THBulletRenderer.BULLET_LEVEL_OF_DETAIL.getQualityLevel(bullet, camPos.x, camPos.y, camPos.z);
                int edgeA = cull.edgeANum;
                int edgeB = cull.edgeBNum;
                this.shouldCull = true;
                Vector3f offset = new Vector3f(0.0f, -0.45f, 0.0f);
                /*RenderUtil.renderSphere(vertexconsumer, posestack_pose, 2,
                        offset.add(0.0f, 0.4f, 0.0f, new Vector3f()),
                        coreScale,
                        edgeA, edgeB, false,
                        new Vec2(0.8f, 1.0f),
                        new Vec2(0.2f, 3.0f),
                        color, 20, coreColor);*/
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 1.2f,
                        offset,
                        scale,
                        edgeA, edgeB, true,
                        new Vec2(0.4f, 2.0f),
                        new Vec2(0.4f, 2.0f),
                        color, color.setAlpha(0), coreColor.multiply(0.3f), true, false);
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale2 = bullet.getScale().mul(new Vector3f(0.14f, 0.14f, 0.3f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(THObjectContainerRenderer.ELLIPSOID_TEST_BUFFER);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderEllipsoid(builder, center, offsetRotation, scale2, color, coreColor, new Vector4f(0.36f, 3.0f, 0.1f, 0.6f));
            }

            /*@Override
            public RenderType getRenderType(THBullet bullet) {
                return RenderTypes.TEST_ELLIPSOID;
            }*/
        }

        public static class ball_small extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                /*poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
                Vector3f scale = new Vector3f(0.2f, 0.2f, 0.2f);
                //Vec3 coreScale = scale.multiply(0.6f,0.6f,0.6f);
                PoseStack.Pose posestack_pose = poseStack.last();
                Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                THBulletRenderer.BULLET_LEVEL_OF_DETAIL cull = THBulletRenderer.BULLET_LEVEL_OF_DETAIL.getQualityLevel(bullet, camPos.x, camPos.y, camPos.z);
                int edgeA = cull.edgeANum;
                int edgeB = cull.edgeBNum;
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 1,
                        ConstantUtil.VECTOR3F_ZERO,
                        scale,
                        edgeA, edgeB, false,
                        new Vec2(0.33f, 6.0f),
                        new Vec2(-0.1f, 1.0f),
                        color, color, coreColor);*/
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.2f, 0.2f, 0.2f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                //RayCastingHelper.renderEllipsoidOnScreen(builder, center, offsetRotation, scale, color, coreColor, new Vector4f(0.33f, 6.0f, -0.1f, 1.0f));
                RayCastingHelper.renderEllipsoid(builder, center, offsetRotation, scale, color, coreColor, new Vector4f(0.33f, 6.0f, -0.1f, 1.0f));
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class ball_mid extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                /*poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
                Vector3f scale = new Vector3f(0.5f, 0.5f, 0.5f);
                //Vec3 coreScale = scale.multiply(0.6f,0.6f,0.6f);
                PoseStack.Pose posestack_pose = poseStack.last();
                Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                THBulletRenderer.BULLET_LEVEL_OF_DETAIL cull = THBulletRenderer.BULLET_LEVEL_OF_DETAIL.getQualityLevel(bullet, camPos.x, camPos.y, camPos.z);
                int edgeA = cull.edgeANum;
                int edgeB = cull.edgeBNum;
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 1,
                        ConstantUtil.VECTOR3F_ZERO,
                        scale,
                        edgeA, edgeB, false,
                        new Vec2(0.5f, 2.0f),
                        new Vec2(0.0f, 2.0f),
                        color, color, coreColor);*/
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.5f, 0.5f, 0.5f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderEllipsoid(builder, center, offsetRotation, scale, color, coreColor, new Vector4f(0.5f, 2.0f, 0.0f, 2.0f));
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class ball_big extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                /*poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
                Vector3f scale = new Vector3f(0.8f, 0.8f, 0.8f);
                //Vec3 coreScale = scale.multiply(0.8f, 0.8f, 0.8f);
                PoseStack.Pose posestack_pose = poseStack.last();
                Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                THBulletRenderer.BULLET_LEVEL_OF_DETAIL cull = THBulletRenderer.BULLET_LEVEL_OF_DETAIL.getQualityLevel(bullet, camPos.x, camPos.y, camPos.z);
                int edgeA = cull.edgeANum;
                int edgeB = cull.edgeBNum;
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 1,
                        ConstantUtil.VECTOR3F_ZERO,
                        scale,
                        edgeA, edgeB, false,
                        new Vec2(0.7f, 2.0f),
                        new Vec2(-0.1f, 2.0f),
                        color, color, coreColor);*/
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(1.0f, 1.0f, 1.0f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderEllipsoid(builder, center, offsetRotation, scale, color, coreColor, new Vector4f(0.7f, 2.0f, -0.1f, 2.0f));
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class ellipse extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                /*poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
                Vector3f scale = new Vector3f(0.5f, 1.0f, 0.5f);
                //Vec3 coreScale = scale.multiply(0.7f, 0.7f, 0.7f);
                PoseStack.Pose posestack_pose = poseStack.last();
                Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                THBulletRenderer.BULLET_LEVEL_OF_DETAIL cull = THBulletRenderer.BULLET_LEVEL_OF_DETAIL.getQualityLevel(bullet, camPos.x, camPos.y, camPos.z);
                int edgeA = cull.edgeANum;
                int edgeB = cull.edgeBNum;
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 1,
                        ConstantUtil.VECTOR3F_ZERO,
                        scale,
                        edgeA, edgeB, false,
                        new Vec2(0.5f, 3.0f),
                        new Vec2(0.0f, 2.0f),
                        color, color.multiply(0.8f), coreColor.multiply(0.9f));*/
                //poseStack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
                //poseStack.mulPose(Axis.YP.rotationDegrees(-180.0F));
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.5f, 0.5f, 1.0f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderEllipsoid(builder, center, offsetRotation, scale, color, coreColor, new Vector4f(0.5f, 1.5f, 0.2f, 0.4f));
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static Camera getCamera(){
            return Minecraft.getInstance().gameRenderer.getMainCamera();
        }

        public static class grain_a extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                /*poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
                Vector3f scale = new Vector3f(0.2f, 0.4f, 0.2f);
                //Vec3 coreScale = scale.multiply(0.6f, 0.6f, 0.6f);
                PoseStack.Pose posestack_pose = poseStack.last();
                Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                THBulletRenderer.BULLET_LEVEL_OF_DETAIL cull = THBulletRenderer.BULLET_LEVEL_OF_DETAIL.getQualityLevel(bullet, camPos.x, camPos.y, camPos.z);
                int edgeA = cull.edgeANum;
                int edgeB = cull.edgeBNum;
                Vector3f offset = new Vector3f(0.0f, -0.1f, 0.0f);
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 2,
                        offset,
                        scale,
                        edgeA, edgeB, false,
                        new Vec2(0.36f, 5.0f),
                        new Vec2(0.1f, 1.0f),
                        color, color.multiply(0.5f), coreColor);*/
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x,rotation.y,rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.2f, 0.2f, 0.4f),new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderEllipsoid(builder, center, offsetRotation, scale, color, coreColor, new Vector4f(0.36f, 5.0f,0.1f, 1.0f));
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class grain_b extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                poseStack.scale(bullet.getScale().x, bullet.getScale().y, bullet.getScale().z);
                Vector3f scale = new Vector3f(0.25f, 0.5f, 0.25f);
                Vector3f coreScale = scale.mul(0.6f, 0.6f, 0.6f, new Vector3f());
                PoseStack.Pose posestack_pose = poseStack.last();
                int edgeA = 6;
                int edgeB = 5;
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 2,
                        ConstantUtil.VECTOR3F_ZERO,
                        coreScale,
                        edgeA, edgeB, false,
                        new Vec2(0.8f, 2.0f),
                        new Vec2(0.0f, 2.0f),
                        color, color.multiply(0.5f), coreColor);
                RenderUtil.renderSphere(vertexconsumer, posestack_pose, 2,
                        ConstantUtil.VECTOR3F_ZERO,
                        scale,
                        edgeA, edgeB, false,
                        new Vec2(0.5f, 2.0f),
                        new Vec2(-0.1f, 3.0f),
                        color, color.multiply(0.5f), coreColor.multiply(0.4f));
            }
        }

        public static class star_big extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x + Mth.DEG_TO_RAD * 90.0f, rotation.y , rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(1.0f, 1.0f, 0.5f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderShape(new VertexBuilder(THObjectContainerRenderer.BUFFER_2), center, offsetRotation, scale.mul(0.66f,new Vector3f()), coreColor, coreColor, new Vector4f(0.7f, 2.0f, -0.1f, 2.0f),RayCastingHelper.Shape.Star);
                RayCastingHelper.renderShape(builder, center, offsetRotation, scale, color, color, new Vector4f(0.7f, 2.0f, -0.1f, 2.0f),RayCastingHelper.Shape.Star);
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class star_small extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x + Mth.DEG_TO_RAD * 90.0f, rotation.y , rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.5f, 0.5f, 0.25f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderShape(new VertexBuilder(THObjectContainerRenderer.BUFFER_2), center, offsetRotation, scale.mul(0.76f,new Vector3f()), coreColor, coreColor, new Vector4f(0.7f, 2.0f, -0.1f, 2.0f),RayCastingHelper.Shape.Star);
                RayCastingHelper.renderShape(builder, center, offsetRotation, scale, color, color, new Vector4f(0.7f, 2.0f, -0.1f, 2.0f),RayCastingHelper.Shape.Star);
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class eighth_note extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.5f, 0.5f, 0.5f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                Matrix4f matrix4f = new Matrix4f();
                matrix4f.scale(scale.x, scale.y, scale.z);
                matrix4f.rotationZ(offsetRotation.z)
                        .mul(new Matrix4f().rotationY(offsetRotation.y))
                        .mul(new Matrix4f().rotationX(offsetRotation.x));
                Vector3f offsetPos = new Vector3f(-0.19f,-0.3f,0.0f);
                Vector3f coreCenter = pos1.subtract(camPos).toVector3f().add(matrix4f.transformPosition(offsetPos));
                RayCastingHelper.renderShape(builder, center, offsetRotation, scale, color, color.multiply(0.1f), new Vector4f(0.4f, 1.0f, 0.2f, 0.9f),RayCastingHelper.Shape.EighthNote);
                RayCastingHelper.renderShape(
                        new VertexBuilder(THObjectContainerRenderer.BUFFER_2),
                        coreCenter,
                        offsetRotation,
                        scale.mul(new Vector3f(0.4f,0.3f,0.29f)),
                        coreColor,
                        coreColor.multiply(0.1f),
                        new Vector4f(-0.6f, 1.0f, -0.4f, 0.9f),
                        RayCastingHelper.Shape.Ellipsoid
                );
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class eighth_rest extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.5f, 0.5f, 0.5f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                Matrix4f matrix4f = new Matrix4f();
                matrix4f.scale(scale.x, scale.y, scale.z);
                matrix4f.rotationZ(offsetRotation.z)
                        .mul(new Matrix4f().rotationY(offsetRotation.y))
                        .mul(new Matrix4f().rotationX(offsetRotation.x));
                Vector3f offsetPos = new Vector3f(-0.19f,-0.3f,0.0f);
                Vector3f coreCenter = pos1.subtract(camPos).toVector3f().add(matrix4f.transformPosition(offsetPos));
                RayCastingHelper.renderShape(builder, center, offsetRotation, scale, color, color.multiply(0.1f), new Vector4f(0.4f, 1.0f, 0.2f, 0.9f),RayCastingHelper.Shape.EighthRest);
                /*RayCastingHelper.renderShape(
                        new VertexBuilder(THObjectContainerRenderer.BUFFER_2),
                        coreCenter,
                        offsetRotation,
                        scale.mul(new Vector3f(0.4f,0.3f,0.29f)),
                        coreColor,
                        coreColor.multiply(0.1f),
                        new Vector4f(-0.6f, 1.0f, -0.4f, 0.9f),
                        RayCastingHelper.Shape.Ellipsoid
                );*/
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }

        public static class quarter_rest extends BulletRenderer {
            public void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer vertexconsumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor) {
                Vector3f rotation = bullet.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = bullet.getScale().mul(new Vector3f(0.5f, 0.5f, 0.5f), new Vector3f());
                VertexBuilder builder = new VertexBuilder(vertexconsumer);
                //Vec3 camPos = renderer.getRenderDispatcher().camera.getPosition();
                Vec3 pos1 = bullet.getOffsetPosition(partialTicks);
                Vector3f center = pos1.subtract(camPos).toVector3f();
                Matrix4f matrix4f = new Matrix4f();
                matrix4f.scale(scale.x, scale.y, scale.z);
                matrix4f.rotationZ(offsetRotation.z)
                        .mul(new Matrix4f().rotationY(offsetRotation.y))
                        .mul(new Matrix4f().rotationX(offsetRotation.x));
                Vector3f offsetPos = new Vector3f(-0.19f,-0.3f,0.0f);
                Vector3f coreCenter = pos1.subtract(camPos).toVector3f().add(matrix4f.transformPosition(offsetPos));
                RayCastingHelper.renderShape(builder, center, offsetRotation, scale, color, color.multiply(0.1f), new Vector4f(0.4f, 1.0f, 0.2f, 0.9f),RayCastingHelper.Shape.QuarterRest);
                /*RayCastingHelper.renderShape(
                        new VertexBuilder(THObjectContainerRenderer.BUFFER_2),
                        coreCenter,
                        offsetRotation,
                        scale.mul(new Vector3f(0.4f,0.3f,0.29f)),
                        coreColor,
                        coreColor.multiply(0.1f),
                        new Vector4f(-0.6f, 1.0f, -0.4f, 0.9f),
                        RayCastingHelper.Shape.Ellipsoid
                );*/
            }

            @Override
            public RenderType getRenderType(THBullet bullet) {
                return getTestRenderType(bullet);
            }
        }
    }

    private static final EnumMap<THBullet.DefaultBulletStyle, BulletRenderer> DefaultBulletRenderers = new EnumMap<>(THBullet.DefaultBulletStyle.class);
    private static final BulletRenderer Bullet2DRenderer = new THBulletRenderers.BulletRenderer.bullet_2d();
    public static void register(THBullet.DefaultBulletStyle bulletStyle, BulletRenderer renderer) {
        DefaultBulletRenderers.put(bulletStyle, renderer);
    }

    public static BulletRenderer getRenderer(THBullet.DefaultBulletStyle bulletStyle) {
        if(bulletStyle.isDefaultBulletStyle()) {
            if (DefaultBulletRenderers.containsKey(bulletStyle)) {
                return DefaultBulletRenderers.get(bulletStyle);
            }
        }
        return Bullet2DRenderer;
    }

    public static BulletRenderer getBullet2DRenderer(){
        return Bullet2DRenderer;
    }

    static {
        register(THBullet.DefaultBulletStyle.arrow_big, new BulletRenderer.arrow_big());
        register(THBullet.DefaultBulletStyle.ball_small, new BulletRenderer.ball_small());
        register(THBullet.DefaultBulletStyle.ball_mid, new BulletRenderer.ball_mid());
        register(THBullet.DefaultBulletStyle.ball_big, new BulletRenderer.ball_big());
        register(THBullet.DefaultBulletStyle.grain_a, new BulletRenderer.grain_a());
        register(THBullet.DefaultBulletStyle.grain_b, new BulletRenderer.grain_b());
        register(THBullet.DefaultBulletStyle.ellipse, new BulletRenderer.ellipse());
        register(THBullet.DefaultBulletStyle.star_big, new BulletRenderer.star_big());
        register(THBullet.DefaultBulletStyle.star_small, new BulletRenderer.star_small());
        register(THBullet.DefaultBulletStyle.eighth_note, new BulletRenderer.eighth_note());
        register(THBullet.DefaultBulletStyle.eighth_rest, new BulletRenderer.eighth_rest());
        register(THBullet.DefaultBulletStyle.quarter_rest, new BulletRenderer.quarter_rest());
    }

    public interface THBulletRendererFactory {
        void render(THBulletRenderer renderer, Vec3 camPos, THBullet bullet, VertexConsumer consumer, PoseStack poseStack, float partialTicks, Color color, Color coreColor);
    }
}
