package com.adrian.thDanmakuCraft.client.gui.widgets;

import com.adrian.thDanmakuCraft.client.renderer.RenderEvents;
import com.adrian.thDanmakuCraft.world.entity.mount.BroomMount;
import com.mojang.blaze3d.platform.Window;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Vector4f;

/**
 * 騎掃帚時的蓄力環。
 *
 * <ul>
 *   <li><b>第一人稱</b>：固定在螢幕中央（準心外圍）的 270° 環 + 百分比。</li>
 *   <li><b>第三人稱</b>：同一個環，但中心改成把 {@code broom.getPositionA()} 從世界座標
 *       投影到螢幕上的位置，半徑也照透視比例（越遠越小）。</li>
 * </ul>
 *
 * <p>投影用的是 {@link RenderEvents#ModelViewMat} / {@link RenderEvents#ProMat}
 * （每幀在實體繪製後抓下來的實際矩陣），所以會跟畫面完全一致，包含 FOV 變化。</p>
 */
@OnlyIn(Dist.CLIENT)
public class BroomMountChargeOverlay implements IGuiOverlay {

    /** 第一人稱的環半徑（GUI 像素）。 */
    private static final float FIRST_PERSON_RADIUS = 30.0F;
    /** 第三人稱時，環在世界中的半徑（格）；螢幕半徑由透視換算。 */
    private static final float WORLD_RADIUS = 1.6F;

    private static final Vec3 circleWorldPosOffset = new Vec3(0.0d,1.0d,0.0d);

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

        float charge = broom.getSyncedChargeProgress(partialTick);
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

        // ---- 環的中心與半徑 ----
        boolean firstPerson = this.minecraft.options.getCameraType() == CameraType.FIRST_PERSON;
        float cx;
        float cy;
        float radius;

        if (firstPerson) {
            cx = width / 2.0F;
            cy = height / 2.0F;
            radius = FIRST_PERSON_RADIUS;
        } else {
            float[] projected = projectToScreen(broom, partialTick, width, height);
            if (projected == null) {
                return;   // 掃帚在相機後面
            }
            cx = projected[0];
            cy = projected[1];
            radius = projected[2];
        }

        if (charge >= 0.985F) {
            radius += Mth.sin(broom.tickCount * 0.8F) * radius * 0.07F;
        }

        // ---- 蓄力環 ----
        // 刻度數量與粗細跟著半徑走，第三人稱放大時才不會變成虛線
        float k = radius / FIRST_PERSON_RADIUS;
        int segments = Mth.clamp((int) (48 * k), 48, 256);
        float startAngle = Mth.PI * 0.75F;     // 左下
        float sweep = Mth.PI * 1.5F;           // 270°

        for (int i = 0; i < segments; i++) {
            float angle = startAngle + sweep * i / segments;
            float ratio = (float) i / segments;
            boolean lit = ratio <= charge;
            int color = lit ? ramp(charge, 235) : ((70 << 24) | 0x00101820);
            drawTick(graphics, cx, cy, angle, radius, k, color);
        }

        // ---- 百分比 / MAX ----
        Font font = this.minecraft.font;
        int textColor = ramp(charge, 255);
        String label = charge >= 0.985F ? "MAX" : ((int) (charge * 100.0F)) + "%";
        int textWidth = font.width(label);
        float textScale = (charge >= 0.985F
                ? 1.0F + 0.10F * Mth.sin(broom.tickCount * 0.45F)
                : 1.0F) * Math.max(1.0F, k * 0.85F);

        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy + radius + 10.0F * k, 0.0F);
        graphics.pose().scale(textScale, textScale, 1.0F);
        graphics.drawString(font, label, -textWidth / 2, 0, textColor, true);
        graphics.pose().popPose();

        // 滿蓄力時，環下方再補一條短橫線當「已就緒」提示
        if (charge >= 0.985F) {
            float pulse = 0.5F + 0.5F * Mth.sin(broom.tickCount * 0.8F);
            int alpha = (int) (120.0F + 135.0F * pulse);
            graphics.fill((int) (cx - 9 * k), (int) (cy + radius) - 2, (int) (cx + 9 * k), (int) (cy + radius) + 1,
                    (alpha << 24) | 0x00FFEFC8);
        }
    }

    /**
     * 把 {@code broom.getPositionA()} 投影到 GUI 座標。
     *
     * @return {@code {x, y, radius}}；掃帚在相機後面時回傳 {@code null}
     */
    private float[] projectToScreen(BroomMount broom, float partialTick, int width, int height) {
        Camera camera = this.minecraft.gameRenderer.getMainCamera();
        Vec3 relative = broom.getPositionA(partialTick).add(circleWorldPosOffset).subtract(camera.getPosition());

        // 世界（相機相對）→ view space
        Vector4f view = new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1.0F);
        RenderEvents.ModelViewMat.transform(view);
        float depth = -view.z;
        if (depth <= 0.05F) {
            return null;
        }

        // view → clip → NDC
        Vector4f clip = new Vector4f(view);
        RenderEvents.ProMat.transform(clip);
        if (clip.w <= 0.0F) {
            return null;
        }

        float x = (clip.x / clip.w * 0.5F + 0.5F) * width;
        float y = (0.5F - clip.y / clip.w * 0.5F) * height;

        // 透視縮放：世界半徑在該深度會佔多少 GUI 像素（ProMat.m11 = 1 / tan(fov/2)）
        float radius = WORLD_RADIUS * RenderEvents.ProMat.m11() * (height * 0.5F) / depth;
        return new float[]{x, y, radius};
    }

    /** 在圓環上畫一小段刻度：把座標系轉到角度上，再畫一條徑向細線。 */
    private static void drawTick(GuiGraphics graphics, float cx, float cy, float angle,
                                 float radius, float k, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0.0F);
        graphics.pose().mulPose(Axis.ZP.rotation(angle));
        graphics.fill(-(int) Math.max(1.0F, k), (int) (-radius - 2.0F * k),
                (int) Math.max(1.0F, k), (int) (-radius + 2.0F * k), color);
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
