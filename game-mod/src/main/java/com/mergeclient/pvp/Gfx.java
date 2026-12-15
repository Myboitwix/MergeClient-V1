package com.mergeclient.pvp;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Smooth drawing for the menu: anti-aliased Inter text, icons and rounded rectangles.
 * Minecraft samples font textures without filtering, so every font and icon exists once per GUI scale
 * and is picked to map 1:1 onto screen pixels.
 */
final class Gfx {
    private Gfx() {}

    private static int scale() {
        return Math.max(1, Math.min(6, (int) Math.round(MinecraftClient.getInstance().getWindow().getScaleFactor())));
    }

    private static Style style(String family) {
        return Style.EMPTY.withFont(Identifier.of(MergeClientPvP.MOD_ID, family + "_" + scale()));
    }

    static Text label(String s, boolean bold) { return Text.literal(s).setStyle(style(bold ? "bold" : "ui")); }

    static int width(String s, boolean bold) { return MinecraftClient.getInstance().textRenderer.getWidth(label(s, bold)); }

    static void text(DrawContext c, String s, float x, float y, int color, boolean bold) {
        draw(c, label(s, bold), x, y, color);
    }

    static void centered(DrawContext c, String s, float cx, float y, int color, boolean bold) {
        text(c, s, cx - width(s, bold) / 2f, y, color, bold);
    }

    private static void draw(DrawContext c, Text t, float x, float y, int color) {
        float k = scale();
        var m = c.getMatrices();
        RenderCompat.push(m);
        try {
            RenderCompat.translate(m, Math.round(x * k) / k, Math.round(y * k) / k, 0f);
            c.drawText(MinecraftClient.getInstance().textRenderer, t, 0, 0, color, false);
        } finally {
            RenderCompat.pop(m);
        }
    }

    /** 20x20 icon centered on cx. Index follows the order of the icon sheet. */
    static void icon(DrawContext c, int index, int cx, int y, int color) {
        int safeIndex = Math.max(0, Math.min(19, index));
        draw(c, Text.literal(String.valueOf((char) (0xE000 + safeIndex))).setStyle(style("icons")), cx - 10, y, color);
    }

    static void gear(DrawContext c, int x, int y, int color) {
        draw(c, Text.literal(String.valueOf((char) 0xE100)).setStyle(style("gear")), x, y, color);
    }

    /** Rounded rectangle rasterized at physical resolution and normalized equally on both axes. */
    static void round(DrawContext c, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int k = scale();
        int pw = w * k, ph = h * k;
        int r = Math.min(radius * k, Math.min(pw, ph) / 2);
        var m = c.getMatrices();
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
