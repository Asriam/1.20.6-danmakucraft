package com.adrian.thDanmakuCraft.events;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.client.LuaScriptSyncClient;
import com.adrian.thDanmakuCraft.client.ModKeys;
import com.adrian.thDanmakuCraft.client.model.BroomMountModel;
import com.adrian.thDanmakuCraft.client.renderer.entity.EntityExampleRenderer;
import com.adrian.thDanmakuCraft.client.renderer.entity.EntityTHObjectContainerRenderer;
import com.adrian.thDanmakuCraft.client.renderer.entity.EntityTHSpellCardRenderer;
import com.adrian.thDanmakuCraft.client.renderer.entity.mount.BroomMountRenderer;
import com.adrian.thDanmakuCraft.init.EntityInit;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = THDanmakuCraftMod.MOD_ID,/* bus = EventBusSubscriber.Bus.MOD,*/ value = Dist.CLIENT)
public class ClientModEvents {
    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event){
        EntityRenderers.register(EntityInit.EXAMPLE_ENTITY.get(), EntityExampleRenderer::new);
        EntityRenderers.register(EntityInit.ENTITY_THOBJECT_CONTAINER.get(), EntityTHObjectContainerRenderer::new);
        EntityRenderers.register(EntityInit.ENTITY_THSPELLCARD.get(), EntityTHSpellCardRenderer::new);
        EntityRenderers.register(EntityInit.BROOM_MOUNT.get(), BroomMountRenderer::new);
        //event.registerEntityRenderer(EntityInit.EXAMPLE_ENTITY.get(), EntityExampleRenderer::new);
        //event.registerEntityRenderer(EntityInit.ENTITY_THOBJECT_CONTAINER.get(), EntityTHObjectContainerRenderer::new);
    }
    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ModKeys.DISMOUNT);
        event.register(ModKeys.OPEN_RT_DEBUG_SCREEN);
    }
    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BroomMountModel.LAYER_LOCATION, BroomMountModel::createBodyLayer);
    }
    /** 登入伺服器時，把本機 config 的 lua 腳本同步給伺服器（OP 限定）。 */
    @SubscribeEvent
    public static void onClientLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        LuaScriptSyncClient.sendLocalScripts();
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event){
        // 診斷用：列出 mixin 到底註冊了哪些設定（正式環境不開 verbose 也看得到）
        try {
            java.util.List<String> configs = org.spongepowered.asm.mixin.MixinEnvironment
                    .getCurrentEnvironment().getMixinConfigs();
            THDanmakuCraftMod.LOGGER.info("[thdanmakucraft] mixin configs = {}", configs);
            THDanmakuCraftMod.LOGGER.info("[thdanmakucraft] 本模組 mixin 設定已註冊? {}",
                    configs.contains("mixins.thdanmakucraft.json"));
        } catch (Throwable error) {
            THDanmakuCraftMod.LOGGER.warn("[thdanmakucraft] 無法讀取 mixin 設定清單", error);
        }
        event.enqueueWork(() -> {

        });
    }
}
