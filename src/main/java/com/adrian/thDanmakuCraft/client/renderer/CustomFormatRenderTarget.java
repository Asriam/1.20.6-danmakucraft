package com.adrian.thDanmakuCraft.client.renderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.lwjgl.opengl.GL30;

/**
 * 可以指定 color texture「internal format」的 {@link RenderTarget}。
 *
 * <p>Minecraft 原版 {@link RenderTarget#createBuffers} 把 color texture 寫死成
 * {@code GL_RGBA8}（{@code _texImage2D(..., 32856, ..., 6408, 5121, null)}），
 * 而且沒有任何 public setter。所以要換格式（例如浮點 HDR）只能覆寫 {@link #createBuffers}。</p>
 *
 * <p>這裡的作法是先 {@code super.createBuffers(...)} 把 FBO / color / depth 都建好，
 * 再用同一個 texture id 重新 {@code _texImage2D} 宣告成自訂 internal format——
 * FBO 的 color attachment 仍指向同一個 texture 物件，所以不用重掛。</p>
 *
 * <p>常用格式（GL30 常數）：</p>
 * <ul>
 *   <li>{@code GL_RGBA8} = 0x8058（原版預設）</li>
 *   <li>{@code GL_RGBA16F} = 0x881A（半精度 HDR，bloom 累加常用）</li>
 *   <li>{@code GL_RGBA32F} = 0x8814（全精度 HDR）</li>
 *   <li>{@code GL_R11F_G11F_B10F} = 0x8C3A（RGB 浮點，無 alpha）</li>
 * </ul>
 * 對應的 format/type 通常是 {@code GL_RGBA} + {@code GL_FLOAT}（浮點）或
 * {@code GL_RGBA} + {@code GL_UNSIGNED_BYTE}（8bit 整數）。
 */
@OnlyIn(Dist.CLIENT)
public class CustomFormatRenderTarget extends RenderTarget {

    private final int colorInternalFormat;
    private final int colorFormat;
    private final int colorType;
    private final int minFilter;
    private final int magFilter;

    public CustomFormatRenderTarget(int width, int height, boolean useDepth, boolean clearError,
                                    int colorInternalFormat, int colorFormat, int colorType) {
        this(width, height, useDepth, clearError, colorInternalFormat, colorFormat, colorType,
                GL30.GL_NEAREST, GL30.GL_NEAREST);
    }

    public CustomFormatRenderTarget(int width, int height, boolean useDepth, boolean clearError,
                                    int colorInternalFormat, int colorFormat, int colorType,
                                    int minFilter, int magFilter) {
        super(useDepth);
        this.colorInternalFormat = colorInternalFormat;
        this.colorFormat = colorFormat;
        this.colorType = colorType;
        this.minFilter = minFilter;
        this.magFilter = magFilter;

        RenderSystem.assertOnRenderThreadOrInit();
        this.resize(width, height, clearError);
    }

    @Override
    public void createBuffers(int width, int height, boolean clearError) {
        // 先用原版邏輯建 FBO + color(RGBA8) + depth + 檢查狀態
        super.createBuffers(width, height, clearError);

        // 再把 color texture 的 storage 重新宣告成自訂 internal format
        RenderSystem.assertOnRenderThreadOrInit();
        GlStateManager._bindTexture(this.colorTextureId);
        GlStateManager._texImage2D(GL30.GL_TEXTURE_2D, 0, this.colorInternalFormat,
                width, height, 0, this.colorFormat, this.colorType, null);
        GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, this.minFilter);
        GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, this.magFilter);
        GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
        GlStateManager._bindTexture(0);

        this.checkStatus();
    }
}
