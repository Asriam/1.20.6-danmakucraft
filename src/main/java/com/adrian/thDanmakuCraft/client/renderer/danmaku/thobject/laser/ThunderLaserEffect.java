package com.adrian.thDanmakuCraft.client.renderer.danmaku.thobject.laser;

import com.adrian.thDanmakuCraft.client.renderer.shader.ShaderLoader;
import com.adrian.thDanmakuCraft.util.io.ResourceLocationUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

public class ThunderLaserEffect {

    private static TextureManager textureManager = Minecraft.getInstance().getTextureManager();
    private static ResourceLocation NOISE_1 = ResourceLocationUtil.thdanmakucraft("textures/danmaku/thunder_laser/noise_1.png");
    private static ResourceLocation NOISE_2 = ResourceLocationUtil.thdanmakucraft("textures/danmaku/thunder_laser/noise_2.png");
    public static void postEffect() {
        ShaderInstance shader = ShaderLoader.THUNDER_LASER_BUFFER_SHADER;
        if(shader == null) return;
        shader.setSampler("Sampler1",textureManager.getTexture(NOISE_1).getId());
    }
}
