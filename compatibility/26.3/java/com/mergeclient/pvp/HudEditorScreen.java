package com.mergeclient.pvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Drag the enabled HUD elements where you want them. */
public final class HudEditorScreen extends Screen {
    private static final int PANEL = 0xF015151B, CARD = 0xFF202129, LINE = 0xFF343640,
            TEXT = 0xFFF2F3F7, DIM = 0xFFA3A5B0;
    private String dragging = null;
    private String selected = "keys";
    private int offsetX, offsetY;

    public HudEditorScreen() { super(Component.literal("MergeClient HUD Editor")); }

    private List<PvPHud.Element> elements() { return PvPHud.layout(Minecraft.getInstance(), true); }

    private static boolean over(PvPHud.Element e, double mx, double my) {
        return mx >= e.x() && mx < e.x() + PvPHud.renderedWidth(e)
                && my >= e.y() && my < e.y() + PvPHud.renderedHeight(e);
    }

    private boolean resetButton(double mx, double my) {
        return mx >= width - 118 && mx < width - 62 && my >= 8 && my < 30;
    }

    private boolean saveButton(double mx, double my) {
        return mx >= width - 58 && mx < width - 8 && my >= 8 && my < 30;
    }

    private boolean closeButton(double mx, double my) {
        return mx >= width - 140 && mx < width - 122 && my >= 8 && my < 30;
    }

    private void resetPositions() {
        for (String key : MergeClientPvP.OPTIONS.stringPropertyNames()) {
            if (key.startsWith("hud.pos.")) MergeClientPvP.OPTIONS.remove(key);
        }
        MergeClientPvP.saveConfig();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0xA00C0D12);
        Gfx.round(c, 8, 8, 238, 22, 5, PANEL);
        c.blit(RenderPipelines.GUI_TEXTURED,
                Identifier.parse(MergeClientPvP.MOD_ID + ":textures/gui/mergeclient-icon.png"),
                12, 11, 0f, 0f, 16, 16, 512, 512);
        Gfx.text(c, "MERGECLIENT HUD STUDIO", 32, 15, TEXT, true);
        List<PvPHud.Element> visibleElements = elements();
        for (PvPHud.Element e : visibleElements) {
            if (e.id().equals(selected)) continue;
            PvPHud.drawElement(Minecraft.getInstance(), c, e);
            boolean hot = !e.id().equals(selected) && (e.id().equals(dragging)
                    || (dragging == null && over(e, mx, my)));
            RenderCompat.drawBorder(c, e.x() - 1, e.y() - 1, PvPHud.renderedWidth(e) + 2, PvPHud.renderedHeight(e) + 2,
                    hot ? MergeClientPvP.accent() : 0x60FFFFFF);
        }
        PvPHud.Element selectedElement = visibleElements.stream()
                .filter(element -> element.id().equals(selected)).findFirst().orElse(null);
        if (selectedElement != null) {
            PvPHud.drawElement(Minecraft.getInstance(), c, selectedElement);
            RenderCompat.drawBorder(c, selectedElement.x() - 2, selectedElement.y() - 2,
                    PvPHud.renderedWidth(selectedElement) + 4, PvPHud.renderedHeight(selectedElement) + 4,
                    MergeClientPvP.accent());
        }
        drawTopButton(c, width - 140, "×", closeButton(mx, my), 18);
        drawTopButton(c, width - 118, "RESET", resetButton(mx, my), 56);
        drawTopButton(c, width - 58, "SAVE", saveButton(mx, my), 50);
    }

    private void drawTopButton(GuiGraphicsExtractor c, int x, String label, boolean hover, int w) {
        Gfx.round(c, x, 8, w, 22, 5, hover ? MergeClientPvP.accent() : CARD);
        Gfx.centered(c, label, x + w / 2f, 15, hover ? 0xFF111116 : TEXT, true);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (closeButton(mx, my)) {
                Minecraft.getInstance().gui.setScreen(null);
                return true;
            }
            if (resetButton(mx, my)) {
                resetPositions();
                return true;
            }
            if (saveButton(mx, my)) {
                MergeClientPvP.saveConfig();
                return true;
            }
            List<PvPHud.Element> list = elements();
            for (int i = list.size() - 1; i >= 0; i--) {
                PvPHud.Element e = list.get(i);
                if (over(e, mx, my)) {
                    selected = e.id();
                    dragging = e.id();
                    // A custom-drawn HUD preview is not a child widget. Capture the screen's
                    // drag state explicitly so Minecraft keeps delivering mouseDragged events.
                    setDragging(true);
                    offsetX = (int) mx - e.x();
                    offsetY = (int) my - e.y();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != null) {
            // 26.x supplies the current cursor position on each drag callback.
            // dx/dy are only movement deltas and must not be added a second time.
            double mx = event.x(), my = event.y();
            PvPHud.Element selected = elements().stream().filter(e -> e.id().equals(dragging)).findFirst().orElse(null);
            if (selected == null) return true;
            int[] position = HudScale.dragPosition((int) mx, (int) my, offsetX, offsetY,
                    width, height, PvPHud.renderedWidth(selected), PvPHud.renderedHeight(selected));
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".x", position[0]);
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".y", position[1]);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        boolean wasDragging = dragging != null;
        dragging = null;
        setDragging(false);
        if (wasDragging) {
            MergeClientPvP.saveConfig();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public void removed() { MergeClientPvP.saveConfig(); }

    @Override public boolean isPauseScreen() { return false; }
}
