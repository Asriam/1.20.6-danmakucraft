package com.adrian.thDanmakuCraft.events;

import com.adrian.thDanmakuCraft.THDanmakuCraftMod;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * 掃帚衝刺的戰鬥效果：衝刺剛開始的幾 tick，騎士免疫物理攻擊。
 *
 * <p>免疫視窗由伺服器端的 {@code BroomMount.ramImmuneTicks} 管理（衝刺開始時設成
 * 5 tick），這裡在傷害進裝甲計算前把它歸零。</p>
 */
@EventBusSubscriber(modid = THDanmakuCraftMod.MOD_ID)
public final class BroomMountCombatEvents {

    private BroomMountCombatEvents() {
    }

    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        if (!(victim.getVehicle() instanceof BroomMount broom) || !broom.isRamImmune()) {
            return;
        }
        if (isPhysicalAttack(event.getSource())) {
            event.setNewDamage(0.0F);
        }
    }

    /** 物理攻擊 = 直接來源是生物（近戰/接觸），且不是火焰 / 爆炸 / 投射物 / 閃電 / 魔法。 */
    private static boolean isPhysicalAttack(DamageSource source) {
        if (!(source.getDirectEntity() instanceof LivingEntity)) {
            return false;
        }
        return !(source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.IS_LIGHTNING)
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO));
    }
}
