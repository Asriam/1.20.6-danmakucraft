package com.adrian.thDanmakuCraft.network.packets;

import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 伺服器 → 客戶端：掃帚衝刺撞到實體，通知騎士「命中」。
 *
 * <p>帶上這次衝刺的蓄力強度，客戶端用來決定減速幅度與音效音高。</p>
 */
public record BroomMountHitPacket(float strength) implements CustomPacketPayload {

    public static final Type<BroomMountHitPacket> TYPE =
            new Type<>(ResourceLocationUtil.thdanmakucraft("broom_mount_hit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BroomMountHitPacket> STREAM_CODEC =
            StreamCodec.of(
                    (buf, packet) -> buf.writeFloat(packet.strength()),
                    buf -> new BroomMountHitPacket(buf.readFloat()));

    public static void handle(BroomMountHitPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player.getVehicle() instanceof BroomMount broom) {
                broom.onRamHit(packet.strength());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
