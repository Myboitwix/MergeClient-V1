package com.mergeclient.pvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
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
            new HudOption("clock", "hud.clock", "Clock", false));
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
        return mx >= width - 118 && mx < width - 62 && my >= 8 && my < 28;
    }

    private boolean saveButton(double mx, double my) {
        return mx >= width - 58 && mx < width - 8 && my >= 8 && my < 28;
    }

    private boolean closeButton(double mx, double my) {
        return mx >= width - 140 && mx < width - 122 && my >= 8 && my < 28;
    }

    private void resetPositions() {
        for (String key : MergeClientPvP.OPTIONS.stringPropertyNames()) {
            if (key.startsWith("hud.pos.")) MergeClientPvP.OPTIONS.remove(key);
        }
        MergeClientPvP.saveConfig();
    }

    private int[] nonOverlappingPosition(PvPHud.Element selected, int x, int y) {
        int w = PvPHud.renderedWidth(selected), h = PvPHud.renderedHeight(selected);
        int maxX = Math.max(0, width - w), maxY = Math.max(0, height - h);
        x = Math.max(0, Math.min(maxX, x));
        y = Math.max(0, Math.min(maxY, y));
        List<PvPHud.Element> others = elements().stream().filter(e -> !e.id().equals(selected.id())).toList();
        if (fits(x, y, w, h, others)) return new int[]{x, y};

        List<Integer> candidateXs = new ArrayList<>();
        List<Integer> candidateYs = new ArrayList<>();
        addCandidate(candidateXs, 0, maxX);
        addCandidate(candidateXs, maxX, maxX);
        addCandidate(candidateYs, 0, maxY);
        addCandidate(candidateYs, maxY, maxY);
        for (PvPHud.Element other : others) {
            int otherW = PvPHud.renderedWidth(other), otherH = PvPHud.renderedHeight(other);
            addCandidate(candidateXs, other.x() - w, maxX);
            addCandidate(candidateXs, other.x() + otherW, maxX);
            addCandidate(candidateYs, other.y() - h, maxY);
            addCandidate(candidateYs, other.y() + otherH, maxY);
        }

        int bestX = x, bestY = y;
        long bestOverlap = Long.MAX_VALUE, bestDistance = Long.MAX_VALUE;
        for (int candidateX : candidateXs) {
            for (int candidateY : candidateYs) {
                long overlap = overlapArea(candidateX, candidateY, w, h, others);
                long distance = Math.abs((long) candidateX - x) + Math.abs((long) candidateY - y);
                if (overlap < bestOverlap || (overlap == bestOverlap && distance < bestDistance)) {
                    bestOverlap = overlap;
                    bestDistance = distance;
                    bestX = candidateX;
                    bestY = candidateY;
                }
            }
        }
        return new int[]{bestX, bestY};
    }

    private static void addCandidate(List<Integer> candidates, int value, int maximum) {
        int bounded = Math.max(0, Math.min(maximum, value));
        if (!candidates.contains(bounded)) candidates.add(bounded);
    }

    private static long overlapArea(int x, int y, int w, int h, List<PvPHud.Element> others) {
        long overlap = 0;
        for (PvPHud.Element other : others) {
            int left = Math.max(x, other.x());
            int top = Math.max(y, other.y());
            int right = Math.min(x + w, other.x() + PvPHud.renderedWidth(other));
            int bottom = Math.min(y + h, other.y() + PvPHud.renderedHeight(other));
            if (right > left && bottom > top) overlap += (long) (right - left) * (bottom - top);
        }
        return overlap;
    }

    private static boolean fits(int x, int y, int w, int h, List<PvPHud.Element> others) {
        for (PvPHud.Element other : others) {
            int otherX = other.x(), otherY = other.y();
            int otherW = PvPHud.renderedWidth(other), otherH = PvPHud.renderedHeight(other);
            if (x < otherX + otherW && x + w > otherX && y < otherY + otherH && y + h > otherY)
                return false;
        }
        return true;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0xA00C0D12);
        Gfx.round(c, 8, 8, 132, 22, 5, PANEL);
        Gfx.round(c, 13, 12, 14, 14, 4, MergeClientPvP.accent());
        Gfx.centered(c, "M", 20, 16, 0xFF111116, true);
        Gfx.text(c, "HUD STUDIO", 34, 15, TEXT, true);
        Gfx.text(c, "DRAG TO POSITION  ·  AVOID OVERLAP", 148, 16, DIM, false);
        drawTopButton(c, width - 140, "×", closeButton(mx, my), 18);
        drawTopButton(c, width - 118, "RESET", resetButton(mx, my), 56);
        drawTopButton(c, width - 58, "SAVE", saveButton(mx, my), 50);
        drawInspector(c, mx, my);
        for (PvPHud.Element e : elements()) {
            PvPHud.drawElement(Minecraft.getInstance(), c, e);
            boolean hot = e.id().equals(selected) || e.id().equals(dragging)
                    || (dragging == null && over(e, mx, my));
            RenderCompat.drawBorder(c, e.x() - 1, e.y() - 1, PvPHud.renderedWidth(e) + 2, PvPHud.renderedHeight(e) + 2,
                    hot ? MergeClientPvP.accent() : 0x60FFFFFF);
        }
    }

    private void drawTopButton(GuiGraphicsExtractor c, int x, String label, boolean hover, int w) {
        Gfx.round(c, x, 8, w, 22, 5, hover ? MergeClientPvP.accent() : CARD);
        Gfx.centered(c, label, x + w / 2f, 15, hover ? 0xFF111116 : TEXT, true);
    }

    private void drawInspector(GuiGraphicsExtractor c, int mx, int my) {
        int x = 8, w = 166, header = 26, row = 12;
        int listHeight = HUD_OPTIONS.size() * row;
        int panelHeight = header + listHeight + 40;
        int y = Math.max(30, Math.min(38, height - panelHeight - 4));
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
            Gfx.text(c, option.label(), x + 11, ry + 2, active ? TEXT : DIM, false);
            Gfx.round(c, x + w - 23, ry + 2, 11, 8, 3,
                    active ? MergeClientPvP.accent() : 0xFF3A3B44);
            Gfx.round(c, x + w - (active ? 16 : 22), ry + 4, 5, 5, 2, 0xFFF5F5F7);
        }
        c.fill(x + 8, scaleY - 2, x + w - 8, scaleY - 1, LINE);
        boolean keysSelected = "keys".equals(selected);
        Gfx.text(c, keysSelected ? "KEY SIZE" : "HUD SCALE", x + 10, scaleY + 4, DIM, true);
        int scale = keysSelected ? PvPHud.keystrokesScalePercent() : PvPHud.hudScale();
        Gfx.centered(c, keysSelected ? scale + "%" : scale + "x", x + 99, scaleY + 4, TEXT, true);
        drawScaleButton(c, x + 124, scaleY + 1, "−", mx, my);
        drawScaleButton(c, x + 143, scaleY + 1, "+", mx, my);
        PvPHud.Element element = elements().stream().filter(e -> e.id().equals(selected)).findFirst().orElse(null);
        if (element != null)
            Gfx.text(c, "X " + element.x() + "   Y " + element.y(), x + 10, scaleY + 19, DIM, false);
        else
            Gfx.text(c, "Select a visible element", x + 10, scaleY + 19, DIM, false);
    }

    private void drawScaleButton(GuiGraphicsExtractor c, int x, int y, String label, int mx, int my) {
        boolean hover = mx >= x && mx < x + 14 && my >= y && my < y + 13;
        Gfx.round(c, x, y, 14, 13, 3, hover ? MergeClientPvP.accent() : CARD);
        Gfx.centered(c, label, x + 7, y + 2, hover ? 0xFF111116 : TEXT, true);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.button();
        if (button == 0) {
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
            int panelX = 8, panelY = Math.max(30, Math.min(38, height - (26 + HUD_OPTIONS.size() * 12 + 40) - 4)), panelW = 166, header = 26, rowH = 12;
            if (mx >= panelX + 6 && mx < panelX + panelW - 6
                    && my >= panelY + header && my < panelY + header + HUD_OPTIONS.size() * rowH) {
                int index = (int) (my - panelY - header) / rowH;
                HudOption option = HUD_OPTIONS.get(index);
                selected = option.id();
                if (mx >= panelX + panelW - 30)
                    MergeClientPvP.setEnabled(option.key(),
                            !MergeClientPvP.enabled(option.key(), option.enabledByDefault()));
                return true;
            }
            int scaleY = panelY + header + HUD_OPTIONS.size() * rowH + 6;
            if (my >= scaleY + 1 && my < scaleY + 14) {
                if ("keys".equals(selected)) {
                    if (mx >= panelX + 124 && mx < panelX + 138)
                        MergeClientPvP.setNumber("hud.keystrokes.scale", Math.max(25, PvPHud.keystrokesScalePercent() - 5));
                    else if (mx >= panelX + 143 && mx < panelX + 157)
                        MergeClientPvP.setNumber("hud.keystrokes.scale", Math.min(200, PvPHud.keystrokesScalePercent() + 5));
                } else if (mx >= panelX + 124 && mx < panelX + 138) {
                    MergeClientPvP.setNumber("hud.scale", Math.max(1, PvPHud.hudScale() - 1));
                } else if (mx >= panelX + 143 && mx < panelX + 157) {
                    MergeClientPvP.setNumber("hud.scale", Math.min(3, PvPHud.hudScale() + 1));
                }
                return true;
            }
            List<PvPHud.Element> list = elements();
            for (int i = list.size() - 1; i >= 0; i--) {
                PvPHud.Element e = list.get(i);
                if (over(e, mx, my)) {
                    selected = e.id();
                    dragging = e.id();
                    offsetX = (int) mx - e.x();
                    offsetY = (int) my - e.y();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mx = event.x(), my = event.y();
        if (dragging != null) {
            PvPHud.Element selected = elements().stream().filter(e -> e.id().equals(dragging)).findFirst().orElse(null);
            if (selected == null) return true;
            int[] position = nonOverlappingPosition(selected, (int) mx - offsetX, (int) my - offsetY);
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".x", position[0]);
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".y", position[1]);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        MergeClientPvP.saveConfig();
        return super.mouseReleased(event);
    }

    @Override public void removed() { MergeClientPvP.saveConfig(); }

    @Override public boolean isPauseScreen() { return false; }
}
