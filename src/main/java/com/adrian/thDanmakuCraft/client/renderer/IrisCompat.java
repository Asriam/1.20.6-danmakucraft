package com.adrian.thDanmakuCraft.client.renderer;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.lang.reflect.Method;

/**
 * Iris / Oculus shaderpack 偵測。
 *
 * <p>純反射呼叫 {@code IrisApi}，所以沒有裝 Iris 的環境也不需要任何依賴；
 * 找不到類別時直接視為「沒有開 shaderpack」。</p>
 *
 * <p>開了 shaderpack 之後，Iris 會接管整個 render pipeline（主 framebuffer、program 綁定、
 * viewport / drawBuffers / blend 狀態），我們這種「自己開離屏 RT → 自訂 shader 全螢幕合成」
 * 的作法沒有辦法保證正確，所以相關的 pass 會先跳過或退回簡單版本。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class IrisCompat {

    private static Method getInstanceMethod;
    private static Method isShaderPackInUseMethod;
    private static boolean unavailable;

    private IrisCompat() {
    }

    /** 目前是否有 shaderpack 生效。 */
    public static boolean isShaderPackActive() {
        if (unavailable) {
            return false;
        }

        if (getInstanceMethod == null) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                getInstanceMethod = api.getMethod("getInstance");
                isShaderPackInUseMethod = api.getMethod("isShaderPackInUse");
            } catch (Throwable ignored) {
                unavailable = true;
                return false;
            }
        }

        try {
            Object instance = getInstanceMethod.invoke(null);
            return Boolean.TRUE.equals(isShaderPackInUseMethod.invoke(instance));
        } catch (Throwable ignored) {
            unavailable = true;
            return false;
        }
    }
}
