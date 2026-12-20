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
    private record HudOption(String id, String key, String label, boolean enabledByDefault) {}
    private static final List<HudOption> HUD_OPTIONS = List.of(
            new HudOption("keys", "hud.keystrokes", "Keystrokes", true),
            new HudOption("fps", "hud.fps", "FPS", true),
            new HudOption("cps", "hud.cps", "CPS", true),
            new HudOption("armor", "hud.armor", "Armor", true),
            new HudOption("ping", "hud.ping", "Ping", true),
            new HudOption("coords", "hud.coords", "Coordinates", true),
            new HudOption("direction", "hud.direction", "Direction", true),
            new HudOption("potions", "hud.potions", "Potion effects", true),
            new HudOption("combo", "hud.combo", "Combo", true),
            new HudOption("reach", "hud.reach", "Reach", false),
            new HudOption("target_info", "hud.target_info", "Target info", false),
            new HudOption("clock", "hud.clock", "Clock", false),
            new HudOption("memory", "hud.memory", "Memory usage", false),
            new HudOption("session", "hud.session", "Session timer", false),
            new HudOption("world_time", "hud.world_time", "World time", false),
            new HudOption("health", "hud.health", "Health", false),
            new HudOption("hunger", "hud.hunger", "Hunger", false),
            new HudOption("held_item", "hud.held_item", "Held item", false));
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

    private int inspectorWidth() { return Math.min(190, Math.max(140, width - 16)); }
    private int inspectorRowHeight() { return Math.max(8, Math.min(16, (height - 110) / HUD_OPTIONS.size())); }
    private int inspectorHeight() { return 26 + HUD_OPTIONS.size() * inspectorRowHeight() + 48; }

    private int[] inspectorPosition(List<PvPHud.Element> elements) {
        int panelWidth = inspectorWidth(), panelHeight = inspectorHeight();
        int[] xs = {8, Math.max(8, (width - panelWidth) / 2), Math.max(8, width - panelWidth - 8)};
        int[] ys = {30, Math.max(30, height - panelHeight - 4)};
        int bestX = xs[0], bestY = ys[0];
        long leastOverlap = Long.MAX_VALUE;
        for (int candidateX : xs) {
            for (int candidateY : ys) {
                long overlap = 0;
                for (PvPHud.Element element : elements) {
                    int left = Math.max(candidateX, element.x());
                    int top = Math.max(candidateY, element.y());
                    int right = Math.min(candidateX + panelWidth, element.x() + PvPHud.renderedWidth(element));
                    int bottom = Math.min(candidateY + panelHeight, element.y() + PvPHud.renderedHeight(element));
                    if (right > left && bottom > top) overlap += (long) (right - left) * (bottom - top);
                }
                if (overlap < leastOverlap) {
                    leastOverlap = overlap;
                    bestX = candidateX;
                    bestY = candidateY;
                }
            }
        }
        return new int[]{bestX, bestY};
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
        Gfx.round(c, 8, 8, 146, 22, 5, PANEL);
        c.blit(RenderPipelines.GUI_TEXTURED,
                Identifier.parse(MergeClientPvP.MOD_ID + ":textures/gui/mergeclient-icon.png"),
                12, 11, 0f, 0f, 16, 16, 512, 512);
        Gfx.text(c, "MERGECLIENT HUD STUDIO", 32, 15, TEXT, true);
        Gfx.text(c, "DRAG TO POSITION", 148, 16, DIM, false);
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
        drawInspector(c, mx, my);
        drawTopButton(c, width - 140, "×", closeButton(mx, my), 18);
        drawTopButton(c, width - 118, "RESET", resetButton(mx, my), 56);
        drawTopButton(c, width - 58, "SAVE", saveButton(mx, my), 50);
    }

    private void drawTopButton(GuiGraphicsExtractor c, int x, String label, boolean hover, int w) {
        Gfx.round(c, x, 8, w, 22, 5, hover ? MergeClientPvP.accent() : CARD);
        Gfx.centered(c, label, x + w / 2f, 15, hover ? 0xFF111116 : TEXT, true);
    }

    private void drawInspector(GuiGraphicsExtractor c, int mx, int my) {
        int[] position = inspectorPosition(elements());
        int x = position[0], w = inspectorWidth(), header = 26, row = inspectorRowHeight();
        int listHeight = HUD_OPTIONS.size() * row;
        int panelHeight = header + listHeight + 48;
        int y = position[1];
        int scaleY = y + header + listHeight + 6;
        Gfx.round(c, x, y, w, panelHeight, 7, PANEL);
        Gfx.text(c, "HUD ELEMENTS", x + 10, y + 5, TEXT, true);
        Gfx.text(c, "LIVE PREVIEW", x + 10, y + 15, DIM, false);
        c.fill(x + 8, y + header - 1, x + w - 8, y + header, LINE);
        for (int i = 0; i < HUD_OPTIONS.size(); i++) {
            HudOption option = HUD_OPTIONS.get(i);
            int ry = y + header + i * row;
            boolean active = MergeClientPvP.enabled(option.key(), option.enabledByDefault());
            boolean hover = mx >= x + 6 && mx < x + w - 6 && my >= ry && my < ry + row;
            boolean focused = option.id().equals(selected);
            if (hover || focused) Gfx.round(c, x + 5, ry + 1, w - 10, row - 1, 3,
                    focused ? 0x603B2A4D : CARD);
            Gfx.text(c, option.label(), x + 11, ry + Math.max(1, (row - 8) / 2), active ? TEXT : DIM, false);
            Gfx.round(c, x + w - 29, ry + Math.max(1, (row - 10) / 2), 20, 10, 4,
                    active ? MergeClientPvP.accent() : 0xFF3A3B44);
            Gfx.round(c, x + w - (active ? 18 : 28), ry + Math.max(3, (row - 6) / 2), 6, 6, 3, 0xFFF5F5F7);
        }
        c.fill(x + 8, scaleY - 2, x + w - 8, scaleY - 1, LINE);
        Gfx.text(c, "HUD SCALE", x + 10, scaleY + 4, DIM, true);
        Gfx.centered(c, PvPHud.scalePercent(selected) + "%", x + 99, scaleY + 4, TEXT, true);
        drawScaleButton(c, x + 124, scaleY + 1, "−", mx, my);
        drawScaleButton(c, x + 143, scaleY + 1, "+", mx, my);
        PvPHud.Element element = elements().stream().filter(e -> e.id().equals(selected)).findFirst().orElse(null);
        String label = HUD_OPTIONS.stream().filter(option -> option.id().equals(selected))
                .map(HudOption::label).findFirst().orElse(selected);
        Gfx.text(c, "SELECTED: " + label, x + 10, scaleY + 17, TEXT, true);
        Gfx.text(c, element == null ? "Enable in list to preview"
                : "X " + element.x() + "   Y " + element.y(), x + 10, scaleY + 29, DIM, false);
    }

    private void drawScaleButton(GuiGraphicsExtractor c, int x, int y, String label, int mx, int my) {
        boolean hover = mx >= x && mx < x + 14 && my >= y && my < y + 13;
        Gfx.round(c, x, y, 14, 13, 3, hover ? MergeClientPvP.accent() : CARD);
        Gfx.centered(c, label, x + 7, y + 2, hover ? 0xFF111116 : TEXT, true);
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
            int[] panel = inspectorPosition(elements());
            int panelX = panel[0], panelY = panel[1], panelW = inspectorWidth(), header = 26, rowH = inspectorRowHeight();
            if (mx >= panelX + 6 && mx < panelX + panelW - 6
                    && my >= panelY + header && my < panelY + header + HUD_OPTIONS.size() * rowH) {
                int index = (int) (my - panelY - header) / rowH;
                HudOption option = HUD_OPTIONS.get(index);
                selected = option.id();
                // The whole option row is the hit target, not only the tiny visual switch.
                // This makes the ON/OFF control reliable at every GUI scale.
                MergeClientPvP.setEnabled(option.key(),
                        !MergeClientPvP.enabled(option.key(), option.enabledByDefault()));
                return true;
            }
            int scaleY = panelY + header + HUD_OPTIONS.size() * rowH + 6;
            if (my >= scaleY + 1 && my < scaleY + 14) {
                if (mx >= panelX + 124 && mx < panelX + 138) {
                    MergeClientPvP.setNumber("hud.scale", Math.max(25, PvPHud.hudScale() - 5));
                    return true;
                }
                if (mx >= panelX + 143 && mx < panelX + 157) {
                    MergeClientPvP.setNumber("hud.scale", Math.min(200, PvPHud.hudScale() + 5));
                    return true;
                }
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
