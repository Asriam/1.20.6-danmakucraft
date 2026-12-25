package com.adrian.thDanmakuCraft.network;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.network.packets.BroomMountHitPacket;
import com.adrian.thDanmakuCraft.network.packets.BroomMountMovePacket;
import com.adrian.thDanmakuCraft.network.packets.LuaScriptSyncPacket;
import com.adrian.thDanmakuCraft.network.packets.THObjectContainerPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * NeoForge payload 註冊（取代 Forge 的 SimpleChannel）。
 */
@EventBusSubscriber(modid = THDanmakuCraftMod.MOD_ID/*, bus = EventBusSubscriber.Bus.MOD*/)
public final class PacketHandler {

    private PacketHandler() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(THObjectContainerPacket.TYPE, THObjectContainerPacket.STREAM_CODEC,
                THObjectContainerPacket::handle);

        registrar.playToServer(BroomMountMovePacket.TYPE, BroomMountMovePacket.STREAM_CODEC,
                BroomMountMovePacket::handle);

        registrar.playToClient(BroomMountHitPacket.TYPE, BroomMountHitPacket.STREAM_CODEC,
                BroomMountHitPacket::handle);

        registrar.playToServer(LuaScriptSyncPacket.TYPE, LuaScriptSyncPacket.STREAM_CODEC,
                LuaScriptSyncPacket::handle);
    }

    public static void sendToServer(THObjectContainerPacket packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void sendToServer(CustomPacketPayload packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void sendBroomMountMove(BroomMountMovePacket packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void sendBroomMountMoveClient(BroomMountMovePacket packet, ServerPlayer player) {
        PacketDistributor.sendToPlayer(player,packet);
    }

    public static void sendToPlayer(CustomPacketPayload packet, ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, packet);
    }

    public static void sendToAllClient(CustomPacketPayload packet) {
        PacketDistributor.sendToAllPlayers(packet);
    }
}
