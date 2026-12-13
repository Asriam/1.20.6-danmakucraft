package com.adrian.thDanmakuCraft.client.renderer;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;

import java.util.List;

public class MyRenderTargets {
    private static final List<RenderTarget> autoResizeTargetList = Lists.newArrayList();
    public static RenderTarget CurrentWritingRenderTarget;

    public static final RenderTarget TEST_RENDER_TARGET = createRenderTarget(1000,1000,true,true);
    public static final RenderTarget DEPTH_BUFFER =       createRenderTarget(1000,1000,true,true);
    public static final RenderTarget SPELLCARD_AURA_TARGET =    createRenderTarget(2000,2000,true, true);
    public static final RenderTarget SPELLCARD_AURA_TARGET_2 =  createRenderTarget(2000,2000,true, true);
    public static final RenderTarget DEPTH_BUFFER_TARGET =      createRenderTarget(2000,2000,true, true);
    public static final RenderTarget AURA_DEPTH_BUFFER_TARGET = createRenderTarget(2000,2000,true,true);
    public static final RenderTarget DANMAKU_RENDER_TARGET =    createRenderTarget(2000,2000,true,true);
    public static final RenderTarget BROOM_EFFECT_TARGET =      createRenderTarget(2000,2000,true,true);
    public static final RenderTarget BROOM_RING_TARGET =        createRenderTarget(2000,2000,true,true);
    public static final RenderTarget HIT_BOX_TARGET =           createRenderTarget(2000,2000,true, true);
    public static final RenderTarget THUNDER_LASER_BUFFER_TARGET =     createRenderTarget(2000,200,true, false);
    public static final RenderTarget THUNDER_LASER_TARGET =     createRenderTarget(2000,200,true, false);

    public static void onResizeScreen(){
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        int[] window = new int[]{target.width, target.height};
        /*SPELLCARD_AURA_TARGET.resize(window[0], window[1], Minecraft.ON_OSX);
        AURA_DEPTH_BUFFER_TARGET.resize(window[0], window[1], Minecraft.ON_OSX);
        DEPTH_BUFFER_TARGET.resize(window[0], window[1], Minecraft.ON_OSX);
        DEPTH_BUFFER.resize(window[0], window[1], Minecraft.ON_OSX);
        DANMAKU_RENDER_TARGET.resize(window[0], window[1], Minecraft.ON_OSX);
        HIT_BOX_TARGET.resize(window[0], window[1], Minecraft.ON_OSX);
        BROOM_EFFECT_TARGET.resize(window[0], window[1], Minecraft.ON_OSX);
        BROOM_RING_TARGET.resize(window[0], window[1], Minecraft.ON_OSX);*/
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

    public static RenderTarget getCurrentWritingRenderTarget(){
        return CurrentWritingRenderTarget;
    }
}
