package com.mergeclient.pvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Drag the enabled HUD elements where you want them. */
public final class HudEditorScreen extends Screen {
    private String dragging = null;
    private int offsetX, offsetY;

    public HudEditorScreen() { super(Component.literal("MergeClient HUD Editor")); }

    private List<PvPHud.Element> elements() { return PvPHud.layout(Minecraft.getInstance(), true); }

    private static boolean over(PvPHud.Element e, double mx, double my) {
        int s = PvPHud.hudScale();
        return mx >= e.x() && mx < e.x() + e.w() * s && my >= e.y() && my < e.y() + e.h() * s;
    }

    private boolean resetButton(double mx, double my) {
        return mx >= width - 122 && mx < width - 8 && my >= 8 && my < 26;
    }

    private void resetPositions() {
        for (String key : MergeClientPvP.OPTIONS.stringPropertyNames()) {
            if (key.startsWith("hud.pos.")) MergeClientPvP.OPTIONS.remove(key);
        }
        MergeClientPvP.saveConfig();
    }

    private int[] nonOverlappingPosition(PvPHud.Element selected, int x, int y) {
        int scale = PvPHud.hudScale();
        int w = selected.w() * scale, h = selected.h() * scale;
        int maxX = Math.max(0, width - w), maxY = Math.max(0, height - h);
        x = Math.max(0, Math.min(maxX, x));
        y = Math.max(0, Math.min(maxY, y));
        List<PvPHud.Element> others = elements().stream().filter(e -> !e.id().equals(selected.id())).toList();
        if (fits(x, y, w, h, others, scale)) return new int[]{x, y};

        int bestX = x, bestY = y;
        long bestDistance = Long.MAX_VALUE;
        for (PvPHud.Element other : others) {
            int otherW = other.w() * scale, otherH = other.h() * scale;
            int[][] candidates = {
                    {other.x() - w, y}, {other.x() + otherW, y},
                    {x, other.y() - h}, {x, other.y() + otherH},
                    {other.x() - w, other.y() - h}, {other.x() + otherW, other.y() + otherH}
            };
            for (int[] candidate : candidates) {
                int candidateX = Math.max(0, Math.min(maxX, candidate[0]));
                int candidateY = Math.max(0, Math.min(maxY, candidate[1]));
                if (!fits(candidateX, candidateY, w, h, others, scale)) continue;
                long distance = Math.abs((long) candidateX - x) + Math.abs((long) candidateY - y);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    bestX = candidateX;
                    bestY = candidateY;
                }
            }
        }
        return new int[]{bestX, bestY};
    }

    private static boolean fits(int x, int y, int w, int h, List<PvPHud.Element> others, int scale) {
        for (PvPHud.Element other : others) {
            int otherX = other.x(), otherY = other.y();
            int otherW = other.w() * scale, otherH = other.h() * scale;
            if (x < otherX + otherW && x + w > otherX && y < otherY + otherH && y + h > otherY)
                return false;
        }
        return true;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0x90000000);
        Gfx.centered(c, "HUD Editor", width / 2f, height / 2f - 40, 0xFFF2F3F5, true);
        Gfx.centered(c, "Drag an element to move it. Press Esc when you are done.", width / 2f, height / 2f - 26, 0xFF9A9DA6, false);
        c.fill(width - 122, 8, width - 8, 26, 0xFF090909);
        RenderCompat.drawBorder(c, width - 122, 8, 114, 18, MergeClientPvP.accent());
        Gfx.centered(c, "RESET POSITIONS", width - 65, 13, 0xFFF2F3F5, true);
        int s = PvPHud.hudScale();
        for (PvPHud.Element e : elements()) {
            PvPHud.drawElement(Minecraft.getInstance(), c, e);
            boolean hot = e.id().equals(dragging) || (dragging == null && over(e, mx, my));
            RenderCompat.drawBorder(c, e.x() - 1, e.y() - 1, e.w() * s + 2, e.h() * s + 2,
                    hot ? MergeClientPvP.accent() : 0x60FFFFFF);
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.button();
        if (button == 0) {
            if (resetButton(mx, my)) {
                resetPositions();
                return true;
            }
            List<PvPHud.Element> list = elements();
            for (int i = list.size() - 1; i >= 0; i--) {
                PvPHud.Element e = list.get(i);
                if (over(e, mx, my)) {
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
