package com.adrian.thDanmakuCraft.network.packets;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.lua.LuaCore;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客戶端 → 伺服器：把本地 config 目錄裡的 Lua 腳本同步到伺服器並重新載入。
 *
 * <p>本機（單人）的 {@code config/thdanmakucraft/scripts} 是由整合伺服器直接讀取的；
 * 但連到 dedicated server 時，伺服器只讀它自己的 config 目錄，玩家在本機編輯器
 * 寫的腳本不會出現在那邊。這封包在進入伺服器／在編輯器存檔時，把本機 scripts
 * 下的 {@code .lua} 檔一併送過去，讓伺服器也能定義／執行這些腳本。</p>
 *
 * <p>只有 OP（權限等級 ≥ 2）才能覆寫伺服器的腳本，避免一般玩家遠端執行任意 Lua。</p>
 */
public record LuaScriptSyncPacket(Map<String, byte[]> scripts) implements CustomPacketPayload {

    public static final Type<LuaScriptSyncPacket> TYPE =
            new Type<>(ResourceLocationUtil.thdanmakucraft("lua_script_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LuaScriptSyncPacket> STREAM_CODEC =
            StreamCodec.of(LuaScriptSyncPacket::encode, LuaScriptSyncPacket::decode);

    /** 一次最多接受/傳送的檔案數。 */
    public static final int MAX_FILES = 256;
    /** 一次最多接受/傳送的總位元組數，避免封包過大。 */
    public static final long MAX_TOTAL_BYTES = 1024L * 1024L;

    private static void encode(RegistryFriendlyByteBuf buf, LuaScriptSyncPacket packet) {
        buf.writeVarInt(packet.scripts().size());
        for (Map.Entry<String, byte[]> entry : packet.scripts().entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeByteArray(entry.getValue());
        }
    }

    private static LuaScriptSyncPacket decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<String, byte[]> scripts = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            scripts.put(buf.readUtf(), buf.readByteArray());
        }
        return new LuaScriptSyncPacket(scripts);
    }

    public static void handle(LuaScriptSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!player.hasPermissions(2)) {
                THDanmakuCraftMod.LOGGER.warn(
                        "[thdanmakucraft] {} 嘗試同步 lua 腳本，但沒有 OP 權限，已忽略",
                        player.getName().getString());
                return;
            }
            int written = applyOnServer(packet.scripts());
            if (written >= 0) {
                player.sendSystemMessage(Component.literal(
                        "[thdanmakucraft] 已同步 " + written + " 個本機 lua 腳本到伺服器"));
            }
        });
    }

    /**
     * 把收到的腳本寫進伺服器自己的 {@code config/thdanmakucraft/scripts}，
     * 然後重新載入 Lua（等同在伺服器上執行 {@code /refresh_lua_lib}）。
     *
     * @return 寫入的檔案數；失敗回傳 -1
     */
    public static int applyOnServer(Map<String, byte[]> scripts) {
        try {
            Path root = LuaCore.userScriptsDir();
            Files.createDirectories(root);

            int written = 0;
            long total = 0;
            for (Map.Entry<String, byte[]> entry : scripts.entrySet()) {
                if (written >= MAX_FILES) {
                    break;
                }
                String relative = entry.getKey() == null ? "" : entry.getKey().replace('\\', '/');
                if (relative.isEmpty() || relative.startsWith("/") || relative.contains("..")) {
                    continue;
                }
                byte[] data = entry.getValue() == null ? new byte[0] : entry.getValue();
                if (total + data.length > MAX_TOTAL_BYTES) {
                    break;
                }
                // 只收 .lua，避免蓋到其他東西
                if (!relative.endsWith(".lua")) {
                    continue;
                }
                Path target = root.resolve(relative).normalize();
                if (!target.startsWith(root)) {
                    continue;
                }
                Files.createDirectories(target.getParent());
                Files.write(target, data);
                total += data.length;
                written++;
            }

            THDanmakuCraftMod.LOGGER.info(
                    "[thdanmakucraft] 已同步 {} 個本機 lua 腳本到伺服器的 {}",
                    written, root);
            LuaCore.refreshLuaLib();
            return written;
        } catch (Throwable error) {
            THDanmakuCraftMod.LOGGER.error("[thdanmakucraft] 套用同步的 lua 腳本失敗", error);
            return -1;
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
