package com.mergeclient.pvp;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;

/** Drag the enabled HUD elements where you want them. */
public final class HudEditorScreen extends Screen {
    private String dragging = null;
    private int offsetX, offsetY;

    public HudEditorScreen() { super(Text.literal("MergeClient HUD Editor")); }

    private List<PvPHud.Element> elements() { return PvPHud.layout(MinecraftClient.getInstance(), true); }

    private static boolean over(PvPHud.Element e, double mx, double my) {
        int s = PvPHud.hudScale();
        return mx >= e.x() && mx < e.x() + e.w() * s && my >= e.y() && my < e.y() + e.h() * s;
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0x90000000);
        Gfx.centered(c, "HUD Editor", width / 2f, height / 2f - 40, 0xFFF2F3F5, true);
        Gfx.centered(c, "Drag an element to move it. Press Esc when you are done.", width / 2f, height / 2f - 26, 0xFF9A9DA6, false);
        int s = PvPHud.hudScale();
        for (PvPHud.Element e : elements()) {
            PvPHud.drawElement(MinecraftClient.getInstance(), c, e);
            boolean hot = e.id().equals(dragging) || (dragging == null && over(e, mx, my));
            c.drawBorder(e.x() - 1, e.y() - 1, e.w() * s + 2, e.h() * s + 2, hot ? MergeClientPvP.accent() : 0x60FFFFFF);
        }
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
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
        return super.mouseClicked(mx, my, button);
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging != null) {
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".x", Math.max(0, Math.min(width - 20, (int) mx - offsetX)));
            MergeClientPvP.setNumberQuiet("hud.pos." + dragging + ".y", Math.max(0, Math.min(height - 12, (int) my - offsetY)));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override public boolean mouseReleased(double mx, double my, int button) {
        dragging = null;
        MergeClientPvP.saveConfig();
        return super.mouseReleased(mx, my, button);
    }

    @Override public void removed() { MergeClientPvP.saveConfig(); }

    @Override public boolean shouldPause() { return false; }
}
