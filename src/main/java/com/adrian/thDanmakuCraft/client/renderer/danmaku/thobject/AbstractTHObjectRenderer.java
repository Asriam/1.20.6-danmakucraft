package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject;

import com.adrian.thDanmakuCraft.client.renderer.raycasting.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.THObjectContainerRenderer;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.type.THBlendMode;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;
import org.joml.Vector4f;

@OnlyIn(value = Dist.CLIENT)
public abstract class AbstractTHObjectRenderer<T extends THObject>{

    public static final EntityRenderDispatcher renderDispatcher = Minecraft.getInstance().getEntityRenderDispatcher();

    public AbstractTHObjectRenderer(THObjectRendererProvider.Context context) {
    }

    public abstract void render(T object, Vec3 objectPos, float partialTicks, PoseStack poseStack, VertexBuilder builder);

    public RenderType getRenderType(T object){
        return RenderTypes.RENDER_TYPE_THOBJECT.apply(
                new RenderTypes.RENDER_TYPE_2D_DANMAKU_CONTEXT(
                object.getImage().getTextureLocation(),
                THBlendMode.getBlendMode(object.getBlend()))
        );
    }

    public boolean shouldRender(T object, Frustum frustum, double camX, double camY, double camZ) {
        if (!object.shouldRender(camX,camY,camZ)) {
            return false;
        } else if (object.noCulling) {
            return true;
        } else {
            AABB aabb = object.getBoundingBoxForCulling();
            if (aabb.hasNaN() || aabb.getSize() == 0.0D) {
                aabb = new AABB(object.getX() - 2.0D, object.getY() - 2.0D, object.getZ() - 2.0D, object.getX() + 2.0D, object.getY() + 2.0D, object.getZ() + 2.0D);
            }

            return frustum.isVisible(aabb);
        }
    }

    public void renderHitBox(T object, Vec3 objectPos, Vec3 camPos, float partialTicks){
        renderTHObjectsHitBox(object, camPos, partialTicks);
    }

    /**
     * 依碰撞型別畫出真正的碰撞範圍：
     * AABB / CUBOID 青色線框、SPHERE 綠色三軸圓、ELLIPSOID 黃色旋轉線框。
     */
    static void renderTHObjectsHitBox(@NotNull THObject object, Vec3 camPos, float partialTicks) {
        VertexBuilder builder = new VertexBuilder(THObjectContainerRenderer.HIT_BOX_BUFFER_2);
        switch (object.getCollisionType()) {
            case AABB -> {
                Vector3f scale = object.getSize().toVector3f().mul(0.5f);
                Vec3 pos1 = object.getPosition();
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderShape(builder, center, new Vector3f(), scale, new Color(0,255,255,255), new Color(0,0,0,0), new Vector4f(0.7f, 3.0f, 0.0f, 2.0f), RayCastingHelper.Shape.Cube);
            }
            case OBB -> {
                Vector3f rotation = object.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = object.getSize().toVector3f().mul(0.5f);
                Vec3 pos1 = object.getPosition();
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderShape(builder, center, offsetRotation, scale, new Color(0,255,255,255), new Color(0,0,0,0), new Vector4f(0.7f, 3.0f, 0.0f, 2.0f), RayCastingHelper.Shape.Cube);
            }
            case SPHERE -> {
                Vector3f scale = new Vector3f((float) object.getSize().x);
                Vec3 pos1 = object.getPosition();
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderEllipsoid(builder, center, new Vector3f(), scale, new Color(0,255,255,255), new Color(0,0,0,0), new Vector4f(0.7f, 2.0f, 0.0f, 2.0f));
            }
            case ELLIPSOID -> {
                Vector3f rotation = object.getOffsetRotation(partialTicks);
                Vector3f offsetRotation = new Vector3f(-rotation.x, rotation.y, rotation.z);
                Vector3f scale = object.getSize().toVector3f();
                Vec3 pos1 = object.getPosition();
                Vector3f center = pos1.subtract(camPos).toVector3f();
                RayCastingHelper.renderEllipsoid(builder, center, offsetRotation, scale, new Color(0,255,255,255), new Color(0,0,0,0), new Vector4f(0.7f, 2.0f, 0.0f, 2.0f));
            }
        }
    }

    /** 三個正交大圓組成的線框球（用 LINES 模式，每段 2 個頂點）。 */
    private static void renderWireSphere(PoseStack poseStack, VertexConsumer vertexConsumer, float radius,
                                         float red, float green, float blue, float alpha) {
        final int segments = 24;
        for (int axis = 0; axis < 3; axis++) {
            for (int i = 0; i < segments; i++) {
                double a0 = Mth.TWO_PI * i / segments;
                double a1 = Mth.TWO_PI * (i + 1) / segments;
                addCircleVertex(poseStack, vertexConsumer, axis, a0, radius, red, green, blue, alpha);
                addCircleVertex(poseStack, vertexConsumer, axis, a1, radius, red, green, blue, alpha);
            }
        }
    }

    private static void addCircleVertex(PoseStack poseStack, VertexConsumer vertexConsumer, int axis, double angle,
                                        float radius, float red, float green, float blue, float alpha) {
        float c = (float) Math.cos(angle) * radius;
        float s = (float) Math.sin(angle) * radius;
        float x, y, z;
        switch (axis) {
            case 0 -> { x = 0.0F; y = c; z = s; }
            case 1 -> { x = c; y = 0.0F; z = s; }
            default -> { x = c; y = s; z = 0.0F; }
        }
        vertexConsumer.addVertex(poseStack.last().pose(), x, y, z)
                .setColor(red, green, blue, alpha)
                .setNormal(0.0F, 1.0F, 0.0F);
    }


    public EntityRenderDispatcher getRenderDispatcher(){
        return renderDispatcher;
    }

    public Frustum getFrustum(){
        return Minecraft.getInstance().levelRenderer.getFrustum();
    }
}
