package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.RenderEvents;
import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.mojang.blaze3d.pipeline.RenderTarget;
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
    private static final ShaderInstance SHADER = ShaderLoader.THUNDER_LASER_BUFFER_SHADER;
    private static final RenderTarget TARGET_BUFFER = MyRenderTargets.THUNDER_LASER_BUFFER_TARGET;
    public static void renderThunderLaserTexture(float width, float height, float timer, float laserWidth2, float strength) {
        if(SHADER == null) return;
        SHADER.setSampler("Sampler0",textureManager.getTexture(LASER_BASE).getId());
        SHADER.setSampler("Sampler1",textureManager.getTexture(NOISE_1).getId());
        SHADER.setSampler("Sampler2",textureManager.getTexture(NOISE_2).getId());
        SHADER.setSampler("Sampler3",textureManager.getTexture(COLOR_MAP).getId());
        SHADER.safeGetUniform("ScreenTexSize").set(width, height);
        SHADER.safeGetUniform("Timer").set(timer);
        SHADER.safeGetUniform("LaserSpeed").set(1.0f);
        SHADER.safeGetUniform("LaserWidth").set(laserWidth2);
        SHADER.safeGetUniform("ColorIn").set(1.0f,1.0f,1.0f,1.0f);
        SHADER.safeGetUniform("ColorEnd").set(0.66f,0.74f,1.0f,1.0f);
        SHADER.safeGetUniform("Strength").set(strength);
        SHADER.apply();
        RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();

        TARGET_BUFFER.setClearColor(0.0f,0.0f,0.0f,0.0f);
        TARGET_BUFFER.clear(true);
        TARGET_BUFFER.bindWrite(true);
        RenderEvents.drawFullscreen();
        mainTarget.bindWrite(true);
    }

}
