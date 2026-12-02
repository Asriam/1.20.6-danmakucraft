package com.adrian.thDanmakuCraft.events;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;

/**
 * 玩家騎掃帚時，讓整個玩家模型跟著坐騎的 xRot（俯仰）一起轉。
 */
@EventBusSubscriber(modid = THDanmakuCraftMod.MOD_ID, value = Dist.CLIENT,
        bus = EventBusSubscriber.Bus.GAME)
public final class BroomMountClientEvents {

    private BroomMountClientEvents() {
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!(player.getVehicle() instanceof BroomMount broom)) {
            return;
        }
        LivingEntity passenger = broom.getControllingPassenger();

        float partialTick = event.getPartialTick();
        float pitch = Mth.lerp(partialTick, passenger.xRotO, passenger.getXRot()) * Mth.DEG_TO_RAD;
        float yaw = Mth.lerp(partialTick, passenger.yRotO, passenger.getYRot()) * Mth.DEG_TO_RAD;
        PoseStack poseStack = event.getPoseStack();
        Matrix4f rotateMat =  new Matrix4f();
        rotateMat.rotateYXZ(-yaw,pitch,0.0f);
        poseStack.translate(0.0D, 1.2f, 0.0D);
        poseStack.mulPose(rotateMat);
        Matrix4f rotateMat2 =  new Matrix4f();
        rotateMat2.rotateYXZ(-yaw,0.0f,0.0f);
        poseStack.translate(0.0D,  -1.2f, 0.0D);
        poseStack.mulPose(rotateMat2.invert());
    }
}
