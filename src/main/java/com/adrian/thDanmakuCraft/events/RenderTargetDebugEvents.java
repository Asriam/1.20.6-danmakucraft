package com.adrian.thDanmakuCraft.events;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.client.RenderTargetDebugKeys;
import com.adrian.thDanmakuCraft.client.gui.RenderTargetDebugScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 用 F3 開啟 {@link RenderTargetDebugScreen}。
 */
@EventBusSubscriber(modid = THDanmakuCraftMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class RenderTargetDebugEvents {

    private RenderTargetDebugEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();

        while (RenderTargetDebugKeys.OPEN.consumeClick()) {
            if (minecraft.screen != null) {
                continue;
            }
            // 原版 F3 會同時把偵錯文字打開，這裡立刻關掉，避免關閉 GUI 之後又冒出來
            if (minecraft.getDebugOverlay().showDebugScreen()) {
                minecraft.getDebugOverlay().toggleOverlay();
            }
            minecraft.setScreen(new RenderTargetDebugScreen());
        }
    }
}
