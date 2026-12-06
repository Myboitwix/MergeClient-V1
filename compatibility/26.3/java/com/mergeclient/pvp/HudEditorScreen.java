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

    @Override public void extractRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0x90000000);
        Gfx.centered(c, "HUD Editor", width / 2f, height / 2f - 40, 0xFFF2F3F5, true);
        Gfx.centered(c, "Drag an element to move it. Press Esc when you are done.", width / 2f, height / 2f - 26, 0xFF9A9DA6, false);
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
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".x", Math.max(0, Math.min(width - 20, (int) mx - offsetX)));
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".y", Math.max(0, Math.min(height - 12, (int) my - offsetY)));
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
