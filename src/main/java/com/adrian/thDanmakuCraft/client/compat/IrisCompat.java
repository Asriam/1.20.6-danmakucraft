package com.adrian.thDanmakuCraft.client.compat;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Iris / Oculus 相容層。
 *
 * <p>用反射偵測（不硬依賴 Iris）：{@code net.irisshaders.iris.api.v0.IrisApi}。
 * 有 shader pack 時，畫面深度不再來自我們自己複製的 {@code DEPTH_BUFFER}，
 * 而是直接綁定主 render target 的深度貼圖，避免取樣到已失效/過期的深度。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class IrisCompat {

    private static Boolean cached;
    private static long lastCheck = 0L;
    private static final long CACHE_MS = 500L;

    private IrisCompat() {
    }

    /** 目前是否有 Iris/Oculus shader pack 在使用。 */
    public static boolean isShaderPackInUse() {
        long now = System.currentTimeMillis();
        if (cached != null && now - lastCheck < CACHE_MS) {
            return cached;
        }
        lastCheck = now;
        cached = detect();
        return cached;
    }

    private static boolean detect() {
        try {
            Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            if (api == null) {
                return false;
            }
            Object result = apiClass.getMethod("isShaderPackInUse").invoke(api);
            return Boolean.TRUE.equals(result);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 給 shader 的 {@code DepthBuffer} sampler 用的深度貼圖 id。
     *
     * <p>正常情況用我們自己複製的 {@code MyRenderTargets.DEPTH_BUFFER}；
     * Iris 開啟 shader pack 時直接用主 render target 的深度。</p>
     */
    public static int depthTextureId() {
        if (isShaderPackInUse()) {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (main != null && main.getDepthTextureId() != -1) {
                return main.getDepthTextureId();
            }
        }
        return MyRenderTargets.DEPTH_BUFFER.getDepthTextureId();
    }
}
