package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.RenderEvents;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

public class ThunderLaserEffect {

    private static final TextureManager textureManager = Minecraft.getInstance().getTextureManager();
    private static final ResourceLocation LASER_BASE = ResourceLocationUtil.thdanmakucraft("textures/danmaku/thunder_laser/base.png");
    private static final ResourceLocation NOISE_1 = ResourceLocationUtil.thdanmakucraft("textures/danmaku/thunder_laser/noise_1.png");
    private static final ResourceLocation NOISE_2 = ResourceLocationUtil.thdanmakucraft("textures/danmaku/thunder_laser/noise_2.png");
    private static final ResourceLocation COLOR_MAP = ResourceLocationUtil.thdanmakucraft("textures/danmaku/thunder_laser/color.png");
    private static final ResourceLocation COLOR_MAP_2 = ResourceLocationUtil.thdanmakucraft("textures/danmaku/thunder_laser/color_2.png");
    private static final RenderTarget TARGET_BUFFER = MyRenderTargets.THUNDER_LASER_TEXTURE_BUFFER_TARGET;
    public static void renderThunderLaserTexture(float width, float height, float timer, float laserWidth2, float strength) {
        RenderSystem.assertOnRenderThread();
        ShaderInstance shader = ShaderLoader.THUNDER_LASER_BUFFER_SHADER;
        if(shader == null) return;
        /*GlStateManager._colorMask(true, true, true, false);
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);*/
        //GlStateManager._viewport(0, 0, TARGET_BUFFER.width, TARGET_BUFFER.height);
        shader.setSampler("laser_tex",textureManager.getTexture(LASER_BASE).getId());
        shader.setSampler("noise_tex",textureManager.getTexture(NOISE_1).getId());
        shader.setSampler("noise2_tex",textureManager.getTexture(NOISE_2).getId());
        shader.setSampler("colorRamp_tex",textureManager.getTexture(COLOR_MAP_2).getId());
        shader.safeGetUniform("screen_tex_size").set(width, height);
        shader.safeGetUniform("timer").set(timer);
        shader.safeGetUniform("laserSpeed").set(1.0f);
        shader.safeGetUniform("laserWidth").set(laserWidth2);
        shader.safeGetUniform("colorIn").set(1.0f,1.0f,1.0f,1.0f);
        shader.safeGetUniform("colorEnd").set(0.66f,0.74f,1.0f,1.0f);
        shader.safeGetUniform("strength").set(strength);
        shader.apply();
        //RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
        /*MyRenderTargets.THUNDER_LASER_BUFFER_TARGET.setClearColor(0.0f,0.0f,0.0f,0.0f);
        MyRenderTargets.THUNDER_LASER_BUFFER_TARGET.clear(true);
        MyRenderTargets.THUNDER_LASER_BUFFER_TARGET.bindWrite(true);*/
        RenderEvents.drawFullscreen();
        RenderSystem.defaultBlendFunc();
        shader.clear();
        //System.out.println("aaa");
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
        //mainTarget.bindWrite(true);
    }

}
