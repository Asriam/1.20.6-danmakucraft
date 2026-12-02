package com.adrian.thDanmakuCraft.client.renderer.entity.mount;

import com.adrian.thDanmakuCraft.client.model.BroomMountModel;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.danmaku.thobject.THObject;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;

public class BroomMountRenderer extends EntityRenderer<BroomMount> {

    private static final ResourceLocation TEXTURE =
            ResourceLocationUtil.thdanmakucraft("textures/entity/mount/broom_mount.png");

    private final BroomMountModel<BroomMount> model;

    public BroomMountRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new BroomMountModel<>(context.bakeLayer(BroomMountModel.LAYER_LOCATION));
        this.shadowRadius = 0.6F;
        this.shadowStrength = 0.5F;
    }

    @Override
    public void render(@NotNull BroomMount broomMount, float entityYaw, float partialTicks, PoseStack poseStack,
                       @NotNull MultiBufferSource bufferSource, int packedLight) {
        super.render(broomMount, entityYaw, partialTicks, poseStack, bufferSource, packedLight);

        poseStack.pushPose();
        // Blockbench 模型是 Y 向下，需要翻轉並補回 1.5 格（模型原點在 y = 24px）
        poseStack.scale(1.0F, 1.0F, 1.0F);
        poseStack.translate(0.0D, 1.5D, 0.0D);
        Matrix4f rotateMat =  new Matrix4f();
        LivingEntity passenger = broomMount.getControllingPassenger();
        if (passenger != null) {
            rotateMat.rotateYXZ(
                    -(passenger.getViewYRot(partialTicks)+180.0f) * Mth.DEG_TO_RAD,
                    -passenger.getViewXRot(partialTicks) * Mth.DEG_TO_RAD,
                    0.0f);
        }else {
            rotateMat.rotateYXZ(
                    -(broomMount.getViewYRot(partialTicks)+180.0f) * Mth.DEG_TO_RAD,
                    -broomMount.getViewXRot(partialTicks) * Mth.DEG_TO_RAD,
                    0.0f);
        }
        poseStack.mulPose(rotateMat);

        poseStack.translate(0.0F, -1.5F, 0.0F);

        this.model.setupAnim(broomMount, 0.0F, 0.0F, broomMount.tickCount + partialTicks, 0.0F, 0.0F);

        VertexConsumer vertexConsumer = bufferSource.getBuffer(this.model.renderType(TEXTURE));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(BroomMount entity) {
        return TEXTURE;
    }
}
