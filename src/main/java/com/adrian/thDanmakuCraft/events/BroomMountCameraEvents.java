package com.adrian.thDanmakuCraft.events;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 掃帚蓄力 / 衝刺的鏡頭感：蓄力時視野慢慢拉開（像在吸氣），
 * 放開瞬間再踹一下，然後隨衝刺衰減。
 */
@EventBusSubscriber(modid = THDanmakuCraftMod.MOD_ID, value = Dist.CLIENT)
public final class BroomMountCameraEvents {

    private BroomMountCameraEvents() {
    }

    @SubscribeEvent
    public static void computeFov(ViewportEvent.ComputeFov event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !(minecraft.player.getVehicle() instanceof BroomMount broom)) {
            return;
        }

        float partialTick = (float) event.getPartialTick();
        /*float charge = broom.getChargeProgress(partialTick);

        double fov = event.getFOV();
        // 蓄力：慢慢往外拉，滿蓄力時最寬
        fov += 7.0D * charge * charge;
        // 衝刺：放開瞬間 +24 度，平方衰減
        if (broom.isBoosting()) {
            float progress = broom.getBoostProgress(partialTick);
            fov += 24.0D * Math.pow(1.0F - progress, 2.0D);
        }
        event.setFOV(fov);*/
    }
}
