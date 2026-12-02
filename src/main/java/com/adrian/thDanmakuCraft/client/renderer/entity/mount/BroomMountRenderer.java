package com.adrian.thDanmakuCraft.client.renderer.entity.mount;

import com.adrian.thDanmakuCraft.client.model.BroomMountModel;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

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
    public void render(@NotNull BroomMount broomMount, float entityYaw, float partialTicks, @NotNull PoseStack poseStack,
                       @NotNull MultiBufferSource bufferSource, int packedLight) {
        super.render(broomMount, entityYaw, partialTicks, poseStack, bufferSource, packedLight);

        float charge = broomMount.getChargeProgress(partialTicks);
        float boostTicks = broomMount.isBoosting() ? broomMount.getBoostProgress(partialTicks) : 0.0F;
        // 剛放開時 kick = 1，衝刺結束時 → 0
        float kick = broomMount.isBoosting() ? (1.0F - boostTicks) : 0.0F;

        // 蓄力 / 衝刺特效：畫在實體空間（尚未套用視角旋轉），所以法陣是水平貼地的
        BroomMountChargeFX.render(poseStack, bufferSource, this.entityRenderDispatcher, broomMount, partialTicks);

        poseStack.pushPose();

        poseStack.scale(1.0F, 1.0F, 1.0F);
        poseStack.translate(0.0D, 1.5D, 0.0D);
        Matrix4f rotateMat = new Matrix4f();
        LivingEntity passenger = broomMount.getControllingPassenger();
        Vector3f rot = broomMount.getRotation(partialTicks);
        rotateMat.rotateYXZ(
                rot.y,
                rot.x,
                rot.z);
        poseStack.mulPose(rotateMat);

        // 蓄力時掃帚往後仰（像拉弓），放開瞬間往前壓
        float lean = charge * 9.0F - kick * kick * 22.0F;
        if (lean != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(lean));
        }

        poseStack.translate(0.0F, -1.5F, 0.0F);

        float age = broomMount.tickCount + partialTicks;
        this.model.setupAnim(broomMount, 0.0F, 0.0F, age, 0.0F, 0.0F);
        this.model.applyChargeAnimation(charge, age);

        VertexConsumer vertexConsumer = bufferSource.getBuffer(this.model.renderType(TEXTURE));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);

        // 發光外殼：加法混合再畫一次，蓄得越滿越亮
        /*if (charge > 0.04F) {
            int alpha = (int) (Mth.clamp(charge * 0.85F, 0.0F, 1.0F) * 255.0F);
            int tint = (alpha << 24) | 0x00FFE0B4;
            poseStack.pushPose();
            poseStack.scale(1.02F, 1.02F, 1.02F);
            VertexConsumer glow = bufferSource.getBuffer(RenderType.eyes(TEXTURE));
            this.model.renderToBuffer(poseStack, glow, packedLight, OverlayTexture.NO_OVERLAY, tint);
            poseStack.popPose();
        }*/

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(BroomMount entity) {
        return TEXTURE;
    }
}
