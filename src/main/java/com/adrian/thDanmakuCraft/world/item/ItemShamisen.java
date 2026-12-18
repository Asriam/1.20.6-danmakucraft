package com.adrian.thDanmakuCraft.world.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 三味線（彩蛋物品）：右鍵撥弦，三條弦同時發出不同音高的撥弦聲，並冒出音符粒子。
 *
 * <p>蹲下使用會降一個八度，聽起來低沉一點。</p>
 */
public class ItemShamisen extends Item {

    /** 三條弦的音高（相對基準）。 */
    private static final float[] STRING_PITCHES = {0.55F, 0.70F, 0.85F};

    /** 每次撥弦的冷卻（tick）。 */
    private static final int COOLDOWN_TICKS = 10;

    public ItemShamisen(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!level.isClientSide) {
            float octave = player.isCrouching() ? 0.7F : 1.0F;

            // 三條弦一起撥：三個不同音高的撥弦聲疊起來
            for (float pitch : STRING_PITCHES) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.NOTE_BLOCK_GUITAR, SoundSource.PLAYERS,
                        0.8F, pitch * octave);
            }

            // 音符粒子
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.NOTE,
                        player.getX(), player.getEyeY() + 0.2D, player.getZ(),
                        8, 0.35D, 0.25D, 0.35D, 0.6D);
            }
        }

        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
