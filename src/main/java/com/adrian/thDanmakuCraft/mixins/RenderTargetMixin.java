package com.adrian.thDanmakuCraft.mixins;

import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderTarget.class)
public class RenderTargetMixin {

    @Unique
    RenderTarget danmakuCraft$self(){
        return (RenderTarget) (Object) this;
    }

    @Inject(method = "_bindWrite", at = @At("TAIL"))
    private void _bindWrite(boolean p_83962_, CallbackInfo ci) {
        MyRenderTargets.CurrentWritingRenderTarget = danmakuCraft$self();
    }
}
