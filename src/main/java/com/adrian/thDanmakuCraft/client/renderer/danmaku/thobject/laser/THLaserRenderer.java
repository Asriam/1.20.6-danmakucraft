package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser;

import com.adrian.thDanmakuCraft.client.renderer.RayCastingHelper;
import com.adrian.thDanmakuCraft.client.renderer.type.RenderTypes;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.AbstractTHObjectRenderer;
import com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.THObjectRendererProvider;
import com.adrian.thDanmakuCraft.util.Color;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.laser.THLaser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

@OnlyIn(value = Dist.CLIENT)
public class THLaserRenderer extends AbstractTHObjectRenderer<THLaser> {

    public THLaserRenderer(THObjectRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(THLaser laser, Vec3 laserPos, float partialTicks, PoseStack poseStack, VertexConsumer vertexConsumer) {
        renderLaser(laser, laserPos, partialTicks, vertexConsumer);
    }

    public static void renderLaser(THLaser laser, Vec3 laserPos, float partialTicks, VertexConsumer vertexConsumer){
        Color laserCoreColor = laser.getColor();
        Color laserColor = laser.getLaserColor().multiply(laserCoreColor);
        float laserWidth = laser.getOffsetWidth(partialTicks)/2;
        float laserLength = Math.max(laser.getOffsetLength(partialTicks)/2,0.01f);
        Vector3f rotation = laser.getOffsetRotation(partialTicks);
        Vector3f offsetRotation = new Vector3f(rotation.x,-rotation.y,-rotation.z);
        Vector3f scale = new Vector3f(laserWidth,laserWidth,laserLength);
        VertexBuilder builder = new VertexBuilder(vertexConsumer);
        Vec3 camPos = AbstractTHObjectRenderer.renderDispatcher.camera.getPosition();
        Vector3f head = laserPos.subtract(camPos).toVector3f();
        Vector3f tail = laser.getOffsetEndPos(partialTicks).subtract(camPos).toVector3f();
        float boxWidth = laserWidth * 2.0f;

        RayCastingHelper.renderEllipsoidForLaser(
                builder,
                head,
                tail,
                boxWidth,
                offsetRotation,
                scale.mul(0.6f, 0.6f, 0.9f, new Vector3f()),
                laserCoreColor.multiply(0.6f),
                laserCoreColor,
                new Vector4f(0.0f, 1.0f,0.3f, 1.0f)
        );
        RayCastingHelper.renderEllipsoidForLaser(
                builder,
                head,
                tail,
                boxWidth,
                offsetRotation,
                scale,
                laserColor.multiply(0.6f),
                laserCoreColor,
                new Vector4f(0.0f, 1.0f,0.3f, 1.0f)
        );
    }

    @Override
    public RenderType getRenderType(THLaser laser){
        //return RenderTypes.TEST_ELLIPSOID;
        return RenderTypes.TEST_ELLIPSOID_2;
        //return RenderTypes.TEST_RENDER_TYPE_FUNCTION.apply(new RenderTypes.TEST_RENDER_TYPE_FUNCTION_CONTEXT(THBlendMode.getBlendMode(laser.getBlend()), true));
    }

    @Override
    public boolean shouldRender(THLaser laser, Frustum frustum, double camX, double camY, double camZ) {
        Vec3 closetPoint = laser.getClosetPoint(new Vec3(camX,camY,camZ));
        Vec3 startPos = laser.getPosition();
        Vec3 endPos = laser.getEndPos();
        float width = laser.getWidth();
        return frustum.isVisible(new AABB(
                closetPoint.x-width,closetPoint.y-width,closetPoint.z-width,
                closetPoint.x+width,closetPoint.y+width,closetPoint.z+width
        )) || frustum.isVisible(new AABB(
                startPos.x-width,startPos.y-width,startPos.z-width,
                startPos.x+width,startPos.y+width,startPos.z+width
        )) || frustum.isVisible(new AABB(
                endPos.x-width,endPos.y-width,endPos.z-width,
                endPos.x+width,endPos.y+width,endPos.z+width
        ));
    }

    @Override
    public void renderHitBox(THLaser laser, Vec3 objectPos, float partialTicks, PoseStack poseStack, VertexConsumer vertexConsumer){

    }
}
