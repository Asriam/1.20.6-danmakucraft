package com.adrian.thDanmakuCraft.client;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.lua.LuaCore;
import com.adrian.thDanmakuCraft.network.PacketHandler;
import com.adrian.thDanmakuCraft.network.packets.LuaScriptSyncPacket;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 把本機 {@code config/thdanmakucraft/scripts} 的 Lua 腳本送給目前連上的伺服器。
 *
 * <p>單人遊戲的整合伺服器跟客戶端共用同一個 config 目錄，所以不用送；
 * 只有連到 dedicated server（伺服器讀的是它自己的 config）時才需要同步。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LuaScriptSyncClient {

    private LuaScriptSyncClient() {
    }

    /** 讀取本機 scripts 目錄下所有 .lua，送出 {@link LuaScriptSyncPacket}。 */
    public static void sendLocalScripts() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) {
            return;
        }
        // 單人：整合伺服器用的是同一個 config 目錄，不需要（也不應該）再送一次
        if (minecraft.hasSingleplayerServer()) {
            return;
        }

        Path root = LuaCore.userScriptsDir();
        if (!Files.isDirectory(root)) {
            return;
        }

        Map<String, byte[]> scripts = new LinkedHashMap<>();
        long total = 0;
        try (Stream<Path> stream = Files.walk(root)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".lua"))
                    .sorted()
                    .toList();
            for (Path file : files) {
                if (scripts.size() >= LuaScriptSyncPacket.MAX_FILES) {
                    break;
                }
                byte[] data = Files.readAllBytes(file);
                if (total + data.length > LuaScriptSyncPacket.MAX_TOTAL_BYTES) {
                    break;
                }
                String relative = root.relativize(file).toString().replace('\\', '/');
                scripts.put(relative, data);
                total += data.length;
            }
        } catch (IOException error) {
            THDanmakuCraftMod.LOGGER.warn("[thdanmakucraft] 讀取本機 lua 腳本失敗，無法同步到伺服器", error);
            return;
        }

        if (scripts.isEmpty()) {
            return;
        }

        PacketHandler.sendToServer(new LuaScriptSyncPacket(scripts));
        THDanmakuCraftMod.LOGGER.info("[thdanmakucraft] 已送出 {} 個本機 lua 腳本到伺服器", scripts.size());
    }
}
