package com.adrian.thDanmakuCraft.client.gui.widgets;

import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.platform.Window;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 騎掃帚時的蓄力 HUD：準心外圍一圈 270° 的蓄力環 + 百分比；滿蓄力會脈動並顯示 MAX；
 * 放開衝刺的瞬間整片畫面閃一下白光。
 *
 * <p>世界座標的特效在 {@code BroomMountChargeFX}，這裡只畫螢幕空間的東西。</p>
 */
@OnlyIn(Dist.CLIENT)
public class BroomMountChargeOverlay implements IGuiOverlay {

    private final Minecraft minecraft;

    public BroomMountChargeOverlay() {
        this.minecraft = Minecraft.getInstance();
    }

    @Override
    public boolean shouldRender() {
        return this.minecraft.player != null
                && this.minecraft.player.getVehicle() instanceof BroomMount;
    }

    @Override
    public void render(GuiGraphics graphics, Window window, float partialTick) {
        if (!(this.minecraft.player.getVehicle() instanceof BroomMount broom)) {
            return;
        }

        int width = window.getGuiScaledWidth();
        int height = window.getGuiScaledHeight();
        int cx = width / 2;
        int cy = height / 2;

        float charge = broom.getChargeProgress(partialTick);
        float boost = broom.isBoosting() ? broom.getBoostProgress(partialTick) : 0.0F;

        // ---- 釋放瞬間的白光 ----
        /*if (broom.isBoosting() && boost < 0.3F) {
            float fade = 1.0F - boost / 0.3F;
            int alpha = (int) (fade * fade * 85.0F);
            graphics.fill(0, 0, width, height, (alpha << 24) | 0x00FFFFFF);
        }*/

        if (charge <= 0.01F) {
            return;
        }

        // ---- 蓄力環 ----
        final int segments = 48;
        final float startAngle = Mth.PI * 0.75F;     // 左下
        final float sweep = Mth.PI * 1.5F;           // 270°
        final float radius = 30.0F + (charge >= 0.985F ? Mth.sin(broom.tickCount * 0.8F) * 2.0F : 0.0F);

        for (int i = 0; i < segments; i++) {
            float angle = startAngle + sweep * i / segments;
            float ratio = (float) i / segments;
            boolean lit = ratio <= charge;
            int color = lit ? ramp(charge, 235) : ((70 << 24) | 0x00101820);
            drawTick(graphics, cx, cy, angle, radius, color);
        }

        // ---- 百分比 / MAX ----
        Font font = this.minecraft.font;
        int textColor = ramp(charge, 255);
        String label = charge >= 0.985F ? "MAX" : ((int) (charge * 100.0F)) + "%";
        int textWidth = font.width(label);
        float textScale = charge >= 0.985F
                ? 1.0F + 0.10F * Mth.sin(broom.tickCount * 0.45F)
                : 1.0F;

        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy + radius + 10.0F, 0.0F);
        graphics.pose().scale(textScale, textScale, 1.0F);
        graphics.drawString(font, label, -textWidth / 2, 0, textColor, true);
        graphics.pose().popPose();

        // 滿蓄力時，準心下方再補一條短橫線當「已就緒」提示
        if (charge >= 0.985F) {
            float pulse = 0.5F + 0.5F * Mth.sin(broom.tickCount * 0.8F);
            int alpha = (int) (120.0F + 135.0F * pulse);
            graphics.fill(cx - 9, (int) (cy + radius) - 2, cx + 9, (int) (cy + radius) + 1, (alpha << 24) | 0x00FFEFC8);
        }
    }

    /** 在圓環上畫一小段刻度：把座標系轉到角度上，再畫一條徑向細線。 */
    private static void drawTick(GuiGraphics graphics, int cx, int cy, float angle, float radius, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0.0F);
        graphics.pose().mulPose(Axis.ZP.rotation(angle));
        graphics.fill(-1, (int) -radius - 2, 1, (int) -radius + 2, color);
        graphics.pose().popPose();
    }

    /** 青 → 金 → 白熱。 */
    private static int ramp(float t, int alpha) {
        float c = Mth.clamp(t, 0.0F, 1.0F);
        int r;
        int g;
        int b;
        if (c < 0.65F) {
            float k = c / 0.65F;
            r = (int) Mth.lerp(k, 90.0F, 255.0F);
            g = (int) Mth.lerp(k, 230.0F, 200.0F);
            b = (int) Mth.lerp(k, 255.0F, 80.0F);
        } else {
            float k = (c - 0.65F) / 0.35F;
            r = 255;
            g = (int) Mth.lerp(k, 200.0F, 250.0F);
            b = (int) Mth.lerp(k, 80.0F, 235.0F);
        }
        return (Mth.clamp(alpha, 0, 255) << 24) | (r << 16) | (g << 8) | b;
    }
}
