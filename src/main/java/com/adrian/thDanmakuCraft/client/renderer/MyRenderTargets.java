package com.adrian.thDanmakuCraft.client.renderer;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

import java.util.List;

public class MyRenderTargets {
    private static final Window MinecraftWindow = Minecraft.getInstance().getWindow();

    private static final List<RenderTarget> autoResizeTargetList = Lists.newArrayList();
    public static RenderTarget CurrentWritingRenderTarget;

    public static final RenderTarget TEST_RENDER_TARGET = createRenderTarget(true);
    public static final RenderTarget DEPTH_BUFFER =       createRenderTarget(true);
    public static final RenderTarget SPELLCARD_AURA_TARGET =    createRenderTarget(true);
    public static final RenderTarget SPELLCARD_AURA_TARGET_2 =  createRenderTarget(true);
    public static final RenderTarget DEPTH_BUFFER_TARGET =      createRenderTarget(true);
    public static final RenderTarget AURA_DEPTH_BUFFER_TARGET = createRenderTarget(true);
    public static final RenderTarget DANMAKU_RENDER_TARGET =    createRenderTarget(true);
    public static final RenderTarget BROOM_EFFECT_TARGET =      createRenderTarget(true);
    public static final RenderTarget BROOM_RING_TARGET =        createRenderTarget(true);
    public static final RenderTarget HIT_BOX_TARGET =           createRenderTarget(true);
    public static final RenderTarget THUNDER_LASER_TARGET =     createRenderTarget(true);
    public static final RenderTarget THUNDER_LASER_TEXTURE_BUFFER_TARGET =     createRenderTarget(2000,200,false, false);

    public static void onResizeScreen(){
        //RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        int[] window = new int[]{MinecraftWindow.getWidth(), MinecraftWindow.getHeight()};
        for(RenderTarget t : autoResizeTargetList){
            t.resize(window[0], window[1], Minecraft.ON_OSX);
        }
    }

    public static RenderTarget createRenderTarget(int width, int height, boolean useDepth, boolean autoResize) {
        RenderTarget target = new TextureTarget(width,height,useDepth,Minecraft.ON_OSX);
        if (autoResize) {
            autoResizeTargetList.add(target);
        }
        return target;
    }

    public static RenderTarget createRenderTarget(boolean useDepth) {
        return createRenderTarget(MinecraftWindow.getWidth(), MinecraftWindow.getHeight(), useDepth, true);
    }

    public static RenderTarget getCurrentWritingRenderTarget(){
        return CurrentWritingRenderTarget;
    }
}
