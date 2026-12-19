package com.mergeclient.pvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Smooth drawing for the menu: anti-aliased Inter text, icons and rounded rectangles.
 * Minecraft samples font textures without filtering, so every font and icon exists once per GUI scale
 * and is picked to map 1:1 onto screen pixels.
 */
final class Gfx {
    private Gfx() {}

    private static int scale() {
        return Math.max(1, Math.min(6, Minecraft.getInstance().getWindow().getGuiScale()));
    }

    private static Style style(String family) {
        return Style.EMPTY.withFont(new FontDescription.Resource(
                Identifier.parse(MergeClientPvP.MOD_ID + ":" + family + "_" + scale())));
    }

    static Component label(String s, boolean bold) { return Component.literal(s).setStyle(style(bold ? "bold" : "ui")); }

    static int width(String s, boolean bold) { return Minecraft.getInstance().font.width(label(s, bold).getVisualOrderText()); }

    static void text(GuiGraphicsExtractor c, String s, float x, float y, int color, boolean bold) {
        draw(c, label(s, bold), x, y, color);
    }

    static void centered(GuiGraphicsExtractor c, String s, float cx, float y, int color, boolean bold) {
        text(c, s, cx - width(s, bold) / 2f, y, color, bold);
    }

    private static void draw(GuiGraphicsExtractor c, Component t, float x, float y, int color) {
        float k = scale();
        var m = c.pose();
        RenderCompat.push(m);
        try {
            RenderCompat.translate(m, Math.round(x * k) / k, Math.round(y * k) / k, 0f);
            c.text(Minecraft.getInstance().font, t, 0, 0, color, false);
        } finally {
            RenderCompat.pop(m);
        }
    }

    /** 20x20 icon centered on cx. Index follows the order of the icon sheet. */
    static void icon(GuiGraphicsExtractor c, int index, int cx, int y, int color) {
        int safeIndex = Math.max(0, Math.min(25, index));
        draw(c, Component.literal(String.valueOf((char) (0xE000 + safeIndex))).setStyle(style("icons")), cx - 10, y, color);
    }

    static void gear(GuiGraphicsExtractor c, int x, int y, int color) {
        draw(c, Component.literal(String.valueOf((char) 0xE100)).setStyle(style("gear")), x, y, color);
    }

    /** Rounded rectangle rasterized at physical resolution and normalized equally on both axes. */
    static void round(GuiGraphicsExtractor c, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int k = scale();
        int pw = w * k, ph = h * k;
        int r = Math.min(radius * k, Math.min(pw, ph) / 2);
        var m = c.pose();
        RenderCompat.push(m);
        try {
            RenderCompat.translate(m, (float) x, (float) y, 0f);
            RenderCompat.scale(m, 1f / k, 1f / k, 1f);
            c.fill(0, r, pw, ph - r, color);
            int a = color >>> 24, rgb = color & 0xFFFFFF;
            for (int i = 0; i < r; i++) {
                double dy = r - i - 0.5;
                double inset = r - Math.sqrt(Math.max(0, (double) r * r - dy * dy));
                int full = (int) Math.ceil(inset);
                int edge = (int) Math.round(a * (full - inset));
                for (int row : new int[]{i, ph - 1 - i}) {
                    c.fill(full, row, pw - full, row + 1, color);
                    if (full > 0 && edge > 3) {
                        c.fill(full - 1, row, full, row + 1, (edge << 24) | rgb);
                        c.fill(pw - full, row, pw - full + 1, row + 1, (edge << 24) | rgb);
                    }
                }
            }
        } finally {
            RenderCompat.pop(m);
        }
    }
}
