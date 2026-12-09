package com.adrian.thDanmakuCraft.mixins;

import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 騎掃帚時不要用 Shift 下車（Shift 是減速鍵）。
 * 下車改用 {@code BroomMountKeys.DISMOUNT}（預設 X）。
 */
@Mixin(Player.class)
public abstract class PlayerRideMixin{

    @Unique
    Player danmakuCraft$self(){
        return (Player) (Object) this;
    }

    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void wantsToStopRiding(CallbackInfoReturnable<Boolean> cir) {
        Player self = danmakuCraft$self();
        if (self.getVehicle() instanceof BroomMount) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void causeFallDamage(float p_150093_, float p_150094_, DamageSource damageSource, CallbackInfoReturnable<Boolean> cir) {
        Player self = danmakuCraft$self();
        if (self.getVehicle() instanceof BroomMount) {
            cir.setReturnValue(false);
        }
    }
}
