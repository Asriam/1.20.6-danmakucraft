package com.adrian.thDanmakuCraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * 掃帚坐騎的按鍵（下車用；Shift / Ctrl / 空白鍵都直接讀原版按鍵）。
 */
public final class BroomMountKeys {

    public static final KeyMapping DISMOUNT = new KeyMapping(
            "key.thdanmakucraft.broom_dismount",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_X,
            "key.categories.misc");

    private BroomMountKeys() {
    }
}
