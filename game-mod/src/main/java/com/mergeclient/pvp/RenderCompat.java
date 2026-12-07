package com.mergeclient.pvp;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix3x2fStack;

import java.lang.reflect.Field;

/** Direct adapters for the 3D and 2D GUI matrix APIs used across Minecraft 1.21.x. */
final class RenderCompat {
    private RenderCompat() {}

    // Keep these as mapped invocations; reflected Yarn names do not survive Fabric's runtime remapping.
    static void push(Object matrices) {
        if (matrices instanceof MatrixStack stack) {
            stack.push();
        } else if (matrices instanceof Matrix3x2fStack stack) {
            stack.pushMatrix();
        } else {
            throw unsupportedMatrixStack(matrices);
        }
    }

    static void pop(Object matrices) {
        if (matrices instanceof MatrixStack stack) {
            stack.pop();
        } else if (matrices instanceof Matrix3x2fStack stack) {
            stack.popMatrix();
        } else {
            throw unsupportedMatrixStack(matrices);
        }
    }

    static void translate(Object matrices, float x, float y, float z) {
        if (matrices instanceof MatrixStack stack) {
            stack.translate(x, y, z);
        } else if (matrices instanceof Matrix3x2fStack stack) {
            stack.translate(x, y);
        } else {
            throw unsupportedMatrixStack(matrices);
        }
    }

    static void scale(Object matrices, float x, float y, float z) {
        if (matrices instanceof MatrixStack stack) {
            stack.scale(x, y, z);
        } else if (matrices instanceof Matrix3x2fStack stack) {
            stack.scale(x, y);
        } else {
            throw unsupportedMatrixStack(matrices);
        }
    }

    static void drawSprite(DrawContext context, Sprite sprite, int x, int y, int width, int height) {
        context.drawSpriteStretched(RenderLayer::getGuiTextured, sprite, x, y, width, height);
    }

    /** Draws a one-pixel outline without relying on DrawContext.drawBorder. */
    static void drawBorder(DrawContext context, int x, int y, int width, int height, int color) {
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

    private static IllegalArgumentException unsupportedMatrixStack(Object matrices) {
        return new IllegalArgumentException("Unsupported Minecraft GUI matrix stack: "
                + (matrices == null ? "null" : matrices.getClass().getName()));
    }
}
