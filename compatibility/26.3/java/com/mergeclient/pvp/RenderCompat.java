package com.mergeclient.pvp;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.lang.reflect.Field;
import org.joml.Matrix3x2fStack;

/** Direct adapter for the JOML GUI matrix stack used by Minecraft 26.x. */
final class RenderCompat {
    private RenderCompat() {}

    static void push(Matrix3x2fStack matrices) { matrices.pushMatrix(); }
    static void pop(Matrix3x2fStack matrices) { matrices.popMatrix(); }

    static void translate(Matrix3x2fStack matrices, float x, float y, float z) { matrices.translate(x, y); }

    static void scale(Matrix3x2fStack matrices, float x, float y, float z) { matrices.scale(x, y); }

    static void drawSprite(GuiGraphicsExtractor context, TextureAtlasSprite sprite, int x, int y, int width, int height) {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
    }

    /** Draws a one-pixel outline without relying on GuiGraphicsExtractor.drawBorder. */
    static void drawBorder(GuiGraphicsExtractor context, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) return;
        context.fill(x, y, x + width, y + 1, color);
        context.fill(x, y + height - 1, x + width, y + height, color);
        context.fill(x, y + 1, x + 1, y + height - 1, color);
        context.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    /** Legacy OpenGL framebuffer access is unavailable in newer GPU-backed framebuffer implementations. */
    static int legacyFramebufferId(Object framebuffer) {
        try {
            Field field = framebuffer.getClass().getField("fbo");
            return field.getInt(framebuffer);
        } catch (ReflectiveOperationException e) {
            throw new UnsupportedOperationException("This Minecraft version does not expose a legacy OpenGL framebuffer ID", e);
        }
    }

}
