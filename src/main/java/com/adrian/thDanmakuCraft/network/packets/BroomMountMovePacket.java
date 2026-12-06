package com.adrian.thDanmakuCraft.network.packets;

import com.adrian.thDanmakuCraft.network.PacketHandler;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客戶端 → 伺服器：掃帚坐騎的座標 / 移動同步。
 *
 * <p>移動與操作完全在客戶端模擬，伺服器只負責驗證距離並套用。</p>
 */
public record BroomMountMovePacket(double x, double y, double z,
                                   float yaw, float pitch,
                                   double vx, double vy, double vz,
                                   int chargeTicksO, int chargeTicks,
                                   boolean dismount,
                                   int boostTicks, float boostCharge) implements CustomPacketPayload {

    public static final Type<BroomMountMovePacket> TYPE =
            new Type<>(ResourceLocationUtil.thdanmakucraft("broom_mount_move"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BroomMountMovePacket> STREAM_CODEC =
            StreamCodec.of(BroomMountMovePacket::write, BroomMountMovePacket::read);

    /** 單 tick 允許的最大位移（防作弊 / 防瞬間移動）。 */
    private static final double MAX_STEP_SQR = 32.0D * 32.0D;

    private static void write(RegistryFriendlyByteBuf buf, BroomMountMovePacket packet) {
        buf.writeDouble(packet.x());
        buf.writeDouble(packet.y());
        buf.writeDouble(packet.z());
        buf.writeFloat(packet.yaw());
        buf.writeFloat(packet.pitch());
        buf.writeDouble(packet.vx());
        buf.writeDouble(packet.vy());
        buf.writeDouble(packet.vz());
        buf.writeInt(packet.chargeTicksO);
        buf.writeInt(packet.chargeTicks);
        buf.writeBoolean(packet.dismount());
        buf.writeInt(packet.boostTicks());
        buf.writeFloat(packet.boostCharge());
    }

    private static BroomMountMovePacket read(RegistryFriendlyByteBuf buf) {
        return new BroomMountMovePacket(
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readInt(), buf.readInt(),
                buf.readBoolean(),
                buf.readInt(), buf.readFloat());
    }

    public static void handle(BroomMountMovePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.getVehicle() instanceof BroomMount broom) || broom.getControllingPassenger() != player) {
                return;
            }
            double dx = packet.x() - broom.getX();
            double dy = packet.y() - broom.getY();
            double dz = packet.z() - broom.getZ();
            if (dx * dx + dy * dy + dz * dz > MAX_STEP_SQR) {
                // 位移過大：忽略這個封包（並把玩家拉回坐騎）
                broom.absMoveTo(broom.getX(), broom.getY(), broom.getZ(), broom.getYRot(), broom.getXRot());
                return;
            }

            //broom.absMoveTo(packet.x(), packet.y(), packet.z(), packet.yaw(), packet.pitch());
            broom.setChargeTicks(packet.chargeTicksO(),packet.chargeTicks());
            broom.setServerBoost(packet.boostTicks(), packet.boostCharge());
            broom.setPos(packet.x(), packet.y(), packet.z());
            broom.setYRot(packet.yaw());
            broom.setXRot(packet.pitch);
            broom.setDeltaMovement(packet.vx(), packet.vy(), packet.vz());
            broom.hasImpulse = true;

            // 衝刺撞擊：對範圍內的生物造成傷害 + 擊退（只在伺服器），命中就通知騎士減速 + 音效
            float hitStrength = broom.handleBoostCollision(player);
            if (hitStrength > 0.0F) {
                PacketHandler.sendToPlayer(new BroomMountHitPacket(hitStrength), player);
            }

            if (packet.dismount()) {
                player.stopRiding();
                // 客戶端騎乘時是權威端、會忽略伺服器的增量封包，VecDeltaCodec 的基準點
                // 還停在出生點；下一個 tick 補一次絕對座標，否則客戶端的掃帚會跳回原位。
                broom.scheduleClientPositionSync();
                return;
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
