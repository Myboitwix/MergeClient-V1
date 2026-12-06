package com.mergeclient.pvp;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.Sprite;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Function;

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

    static void drawSprite(DrawContext context, Sprite sprite, int x, int y, int width, int height) {
        for (Method candidate : context.getClass().getMethods()) {
            if (!candidate.getName().equals("drawSpriteStretched") || candidate.getParameterCount() != 6) continue;
            Class<?> pipelineType = candidate.getParameterTypes()[0];
            Object pipeline;
            try {
                if (pipelineType.getName().endsWith("RenderPipeline")) {
                    Class<?> pipelines = Class.forName("net.minecraft.client.gl.RenderPipelines");
                    Field gui = pipelines.getField("GUI_TEXTURED");
                    pipeline = gui.get(null);
                } else if (Function.class.isAssignableFrom(pipelineType)) {
                    // Minecraft 1.21.4 expects Function<Identifier, RenderLayer>, not a
                    // RenderLayer instance. getGuiTextured(Identifier) is the factory
                    // used by DrawContext for the sprite's atlas texture.
                    Class<?> identifier = Class.forName("net.minecraft.util.Identifier");
                    Class<?> layers = Class.forName("net.minecraft.client.render.RenderLayer");
                    Method guiTextured = layers.getMethod("getGuiTextured", identifier);
                    pipeline = (Function<Object, Object>) texture -> {
                        try {
                            return guiTextured.invoke(null, texture);
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException("Could not create the GUI texture render layer", e);
                        }
                    };
                } else {
                    throw new IllegalStateException("Unsupported DrawContext sprite pipeline type: " + pipelineType.getName());
                }
                candidate.invoke(context, pipeline, sprite, x, y, width, height);
                return;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Could not select the GUI texture pipeline for this Minecraft version", e);
            }
        }
        throw new IllegalStateException("DrawContext.drawSpriteStretched is unavailable");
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
