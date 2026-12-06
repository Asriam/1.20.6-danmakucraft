package com.adrian.thDanmakuCraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * RenderTarget 檢視器的按鍵（預設 F3）。
 *
 * <p>F3 原本是原版的偵錯畫面鍵；開啟檢視器時我們會把原版偵錯文字關掉，
 * 所以兩者不會同時出現。</p>
 */
public final class RenderTargetDebugKeys {

    public static final KeyMapping OPEN = new KeyMapping(
            "key.thdanmakucraft.render_target_debug",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F3,
            "key.categories.misc");

    private RenderTargetDebugKeys() {
    }
}
