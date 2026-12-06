package com.mergeclient.pvp;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Small reflection bridge for rendering APIs that changed between Minecraft 1.21 patch releases. */
final class RenderCompat {
    private RenderCompat() {}

    static void push(Object matrices) { invokeNoArgs(matrices, "push", "pushMatrix"); }
    static void pop(Object matrices) { invokeNoArgs(matrices, "pop", "popMatrix"); }

    static void translate(Object matrices, float x, float y, float z) {
        Method two = method(matrices.getClass(), "translate", 2);
        if (two != null) invoke(two, matrices, x, y);
        else invokeRequired(matrices, "translate", x, y, z);
    }

    static void scale(Object matrices, float x, float y, float z) {
        Method two = method(matrices.getClass(), "scale", 2);
        if (two != null) invoke(two, matrices, x, y);
        else invokeRequired(matrices, "scale", x, y, z);
    }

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

    private static void invokeNoArgs(Object target, String first, String second) {
        Method m = method(target.getClass(), first, 0);
        if (m == null) m = method(target.getClass(), second, 0);
        if (m == null) throw new IllegalStateException("No compatible matrix method: " + first + "/" + second);
        invoke(m, target);
    }

    private static void invokeRequired(Object target, String name, Object... args) {
        Method m = method(target.getClass(), name, args.length);
        if (m == null) throw new IllegalStateException("No compatible matrix method: " + name);
        invoke(m, target, args);
    }

    private static Method method(Class<?> type, String name, int count) {
        for (Method m : type.getMethods()) if (m.getName().equals(name) && m.getParameterCount() == count) return m;
        return null;
    }

    private static void invoke(Method method, Object target, Object... args) {
        try { method.invoke(target, args); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("Rendering compatibility call failed: " + method.getName(), e); }
    }
}
