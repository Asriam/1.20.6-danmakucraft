package com.adrian.thDanmakuCraft.client.gui;

import com.adrian.thDanmakuCraft.client.ModKeys;
import com.adrian.thDanmakuCraft.client.renderer.MyRenderTargets;
import com.adrian.thDanmakuCraft.client.renderer.RenderUtil;
import com.adrian.thDanmakuCraft.client.renderer.buffer.VertexBuilder;
import com.adrian.thDanmakuCraft.client.renderer.compat.LegacyBufferBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * 可互動的 RenderTarget 檢視器（真正的 {@link Screen}，不是 GUI layer）。
 *
 * <p>開啟後會自動掃描 {@link LevelRenderer} 與 {@link MyRenderTargets} 裡所有
 * {@link RenderTarget} 欄位（外加主畫面），以縮圖排成格子；滑鼠移到上面會高亮，
 * 點一下會放大到全螢幕檢視，再點一下（或 ESC）回到格子。</p>
 *
 * <p>預設用 F3 開關（見 {@code RenderTargetDebugKeys}），開啟時會順手把原版的
 * F3 偵錯文字關掉，關閉時也不會殘留。</p>
 */
@OnlyIn(Dist.CLIENT)
public class RenderTargetDebugScreen extends Screen {

    private static final int MARGIN = 8;
    private static final int HEADER = 20;
    private static final LegacyBufferBuilder PREVIEW_BUFFER = new LegacyBufferBuilder(8192);

    private record Entry(String name, RenderTarget target) {
    }

    private record Card(Entry entry, int x, int y, int width, int height, int thumbX, int thumbY, int thumbW, int thumbH) {
    }

    private final List<Entry> entries = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private int selected = -1;

    public RenderTargetDebugScreen() {
        super(Component.literal("Render Targets"));
    }

    @Override
    protected void init() {
        super.init();
        this.entries.clear();
        this.cards.clear();
        this.selected = -1;
        this.entries.addAll(collectTargets());
    }

    @Override
    public boolean isPauseScreen() {
        // 不暫停世界，縮圖才會即時更新
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xF0141414);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);

        if (this.selected >= 0 && this.selected < this.entries.size()) {
            this.renderZoomed(graphics, this.entries.get(this.selected));
            return;
        }

        Font font = this.minecraft.font;
        graphics.drawString(font,
                "Render Targets (" + this.entries.size() + ")   —   click to zoom, F3 / ESC to close",
                MARGIN, 6, 0xFFFFFFFF, true);

        this.layoutCards();

        for (int i = 0; i < this.cards.size(); i++) {
            Card card = this.cards.get(i);
            boolean hovered = mouseX >= card.x() && mouseX < card.x() + card.width()
                    && mouseY >= card.y() && mouseY < card.y() + card.height();

            int background = hovered ? 0xFF32506E : 0xFF202020;
            graphics.fill(card.x(), card.y(), card.x() + card.width(), card.y() + card.height(), background);

            RenderTarget target = card.entry().target();
            drawTargetTexture(graphics, target, card.thumbX(), card.thumbY(), card.thumbW(), card.thumbH());

            String label = card.entry().name() + "  " + target.width + "x" + target.height;
            graphics.drawString(font, label, card.thumbX(), card.y() + 2, 0xFFE8E8E8, true);
        }
    }

    /** 依「縮圖最大又塞得下」算出格子位置。 */
    private void layoutCards() {
        this.cards.clear();
        int count = this.entries.size();
        if (count == 0) {
            return;
        }

        int availW = this.width - MARGIN * 2;
        int availH = this.height - MARGIN * 2 - HEADER;

        int columns = 1;
        float bestW = 0.0F;
        for (int cols = 1; cols <= 8; cols++) {
            int rows = (int) Math.ceil(count / (double) cols);
            float cellW = availW / (float) cols;
            float cellH = availH / (float) rows;
            float w = cellW - 8.0F;
            float h = w * 9.0F / 16.0F;
            float maxH = cellH - 22.0F;
            if (h > maxH) {
                h = maxH;
                w = h * 16.0F / 9.0F;
            }
            if (w > bestW) {
                bestW = w;
                columns = cols;
            }
        }

        int rows = (int) Math.ceil(count / (double) columns);
        float cellW = availW / (float) columns;
        float cellH = availH / (float) rows;

        float thumbW = cellW - 8.0F;
        float thumbH = thumbW * 9.0F / 16.0F;
        float maxH = cellH - 22.0F;
        if (thumbH > maxH) {
            thumbH = maxH;
            thumbW = thumbH * 16.0F / 9.0F;
        }

        int tw = Math.max(1, (int) thumbW);
        int th = Math.max(1, (int) thumbH);

        for (int i = 0; i < count; i++) {
            int col = i % columns;
            int row = i / columns;
            int cellX = MARGIN + (int) (col * cellW);
            int cellY = MARGIN + HEADER + (int) (row * cellH);

            int thumbX = cellX + 4;
            int thumbY = cellY + 11;
            int cardW = tw + 8;
            int cardH = th + 15;

            this.cards.add(new Card(this.entries.get(i), cellX, cellY, cardW, cardH, thumbX, thumbY, tw, th));
        }
    }

    private void renderZoomed(GuiGraphics graphics, Entry entry) {
        Font font = this.minecraft.font;
        RenderTarget target = entry.target();

        graphics.drawString(font,
                entry.name() + "   " + target.width + "x" + target.height
                        + "   —   click / ESC to go back, F3 to close",
                MARGIN, 6, 0xFFFFFFFF, true);

        int availW = this.width - MARGIN * 2;
        int availH = this.height - 34;
        float scale = Math.min(availW / (float) target.width, availH / (float) target.height);
        int w = Math.max(1, (int) (target.width * scale));
        int h = Math.max(1, (int) (target.height * scale));
        int x = (this.width - w) / 2;
        int y = 26 + Math.max(0, (availH - h) / 2);

        graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF303030);
        drawTargetTexture(graphics, target, x, y, w, h);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.selected >= 0) {
            this.selected = -1;
            return true;
        }

        for (int i = 0; i < this.cards.size(); i++) {
            Card card = this.cards.get(i);
            if (mouseX >= card.x() && mouseX < card.x() + card.width()
                    && mouseY >= card.y() && mouseY < card.y() + card.height()) {
                this.selected = i;
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == ModKeys.OPEN_RT_DEBUG_SCREEN.getKey().getValue()) {
            this.onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (this.selected >= 0) {
                this.selected = -1;
                return true;
            }
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        // 開啟時我們把原版 F3 文字關掉了；這裡再保險一次，避免關閉後又冒出來
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getDebugOverlay().showDebugScreen()) {
            minecraft.getDebugOverlay().toggleOverlay();
        }
        super.onClose();
    }

    // ------------------------------------------------------------------ 收集 / 繪製

    /** 自動收集：主畫面 + LevelRenderer 的實例欄位 + MyRenderTargets 的靜態欄位。 */
    private static List<Entry> collectTargets() {
        List<Entry> entries = new ArrayList<>();
        Set<RenderTarget> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Minecraft minecraft = Minecraft.getInstance();

        add(entries, seen, "Minecraft.main", minecraft.getMainRenderTarget());

        LevelRenderer levelRenderer = minecraft.levelRenderer;
        if (levelRenderer != null) {
            collectFields(entries, seen, LevelRenderer.class, levelRenderer, false);
        }
        collectFields(entries, seen, MyRenderTargets.class, null, true);

        return entries;
    }

    private static void collectFields(List<Entry> entries, Set<RenderTarget> seen,
                                      Class<?> type, Object instance, boolean staticFields) {
        for (Field field : type.getDeclaredFields()) {
            if (!RenderTarget.class.isAssignableFrom(field.getType())) {
                continue;
            }
            if (Modifier.isStatic(field.getModifiers()) != staticFields) {
                continue;
            }
            try {
                field.setAccessible(true);
                RenderTarget target = (RenderTarget) field.get(staticFields ? null : instance);
                add(entries, seen, type.getSimpleName() + "." + field.getName(), target);
            } catch (Throwable ignored) {
                // 反射失敗就跳過這個欄位
            }
        }
    }

    private static void add(List<Entry> entries, Set<RenderTarget> seen, String name, RenderTarget target) {
        if (target == null || target.width <= 0 || target.height <= 0) {
            return;
        }
        if (!seen.add(target)) {
            return;
        }
        entries.add(new Entry(name, target));
    }

    /** 把 target 的顏色貼圖畫成 quad（framebuffer 上下顛倒，所以 V 反過來）。 */
    private static void drawTargetTexture(GuiGraphics graphics, RenderTarget target, int x, int y, int w, int h) {
        int textureId = target.getColorTextureId();
        if (textureId <= 0 || w <= 0 || h <= 0) {
            return;
        }

        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, textureId);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        Matrix4f pose = graphics.pose().last().pose();
        PREVIEW_BUFFER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        VertexBuilder builder = new VertexBuilder(PREVIEW_BUFFER);

        // POSITION_TEX_COLOR 的元素順序是 Position → UV → Color，所以要用 positionUVColor
        builder.positionUVColor(pose, x, y + h, 0.0F, 0.0F, 0.0F, 255, 255, 255, 255);
        builder.positionUVColor(pose, x + w, y + h, 0.0F, 1.0F, 0.0F, 255, 255, 255, 255);
        builder.positionUVColor(pose, x + w, y, 0.0F, 1.0F, 1.0F, 255, 255, 255, 255);
        builder.positionUVColor(pose, x, y, 0.0F, 0.0F, 1.0F, 255, 255, 255, 255);

        RenderUtil.drawAndClose(PREVIEW_BUFFER.end());
        RenderSystem.disableBlend();
    }
}
