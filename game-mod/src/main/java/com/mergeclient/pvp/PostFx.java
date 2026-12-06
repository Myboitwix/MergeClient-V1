package com.mergeclient.pvp;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.nio.ByteBuffer;

/**
 * Motion blur (frame blending), applied to the world before the HUD is drawn.
 * Uses plain OpenGL and restores every piece of state it touches, so Minecraft's state cache stays valid.
 * Any failure switches the effects off for the session instead of crashing the game.
 */
public final class PostFx {
    private PostFx() {}

    private static final String VERTEX = """
            #version 150 core
            out vec2 uv;
            void main() {
                vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
                uv = p;
                gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
            }
            """;
    private static final String FRAGMENT = """
            #version 150 core
            uniform sampler2D current;
            uniform sampler2D previous;
            uniform int mode;
            uniform float amount;
            in vec2 uv;
            out vec4 color;
            void main() {
                vec4 c = texture(current, uv);
                if (mode == 0) {
                    color = vec4(mix(c.rgb, texture(previous, uv).rgb, amount), c.a);
                } else {
                    float grey = dot(c.rgb, vec3(0.2126, 0.7152, 0.0722));
                    color = vec4(clamp(mix(vec3(grey), c.rgb, amount), 0.0, 1.0), c.a);
                }
            }
            """;

    private static int program, vao, currentTex, historyTex, modeLoc, amountLoc;
    private static int width, height;
    private static boolean historyValid, broken;
    private static long lastNanos;

    /** Called at the end of GameRenderer.renderWorld. */
    public static void apply() {
        boolean blur = MergeClientPvP.enabled("visual.motion_blur", false);
        if (broken || !blur) { historyValid = false; return; }
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight();
        if (w <= 0 || h <= 0) return;

        long now = System.nanoTime();
        double dt = (now - lastNanos) / 1.0e9;
        lastNanos = now;
        if (dt > 0.25) historyValid = false;

        int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int oldActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        int[] colorMask = new int[4];
        GL11.glGetIntegerv(GL11.GL_COLOR_WRITEMASK, colorMask);
        boolean depthMask = GL11.glGetInteger(GL11.GL_DEPTH_WRITEMASK) != 0;
        boolean isBlend = GL11.glIsEnabled(GL11.GL_BLEND), isDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean isCull = GL11.glIsEnabled(GL11.GL_CULL_FACE), isScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] textures = new int[2], samplers = new int[2];
        for (int i = 0; i < 2; i++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            textures[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            samplers[i] = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        }
        try {
            if (program == 0) create();
            for (int i = 0; i < 2; i++) GL33.glBindSampler(i, 0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            if (w != width || h != height) resize(w, h);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, RenderCompat.legacyFramebufferId(mc.getFramebuffer()));
            GL11.glViewport(0, 0, w, h);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDepthMask(false);
            GL11.glColorMask(true, true, true, true);
            GL20.glUseProgram(program);
            GL30.glBindVertexArray(vao);

            if (blur) {
                if (historyValid) {
                    double strength = Math.max(1, Math.min(85, MergeClientPvP.number("motion_blur.strength", 1))) / 100.0;
                    double frames = Math.max(0.1, Math.min(4.0, dt * 60.0)); // same trail length at any frame rate
                    grab(0, currentTex);
                    bind(1, historyTex);
                    pass(0, (float) Math.pow(strength, frames));
                }
                grab(1, historyTex);
                historyValid = true;
            } else {
                historyValid = false;
            }
        } catch (Throwable t) {
            broken = true;
            System.err.println("[MergeClient PvP] Motion blur / saturation disabled: " + t);
        } finally {
            for (int i = 0; i < 2; i++) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
                GL33.glBindSampler(i, samplers[i]);
            }
            GL13.glActiveTexture(oldActive);
            GL20.glUseProgram(oldProgram);
            GL30.glBindVertexArray(oldVao);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GL11.glColorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0);
            GL11.glDepthMask(depthMask);
            restore(GL11.GL_BLEND, isBlend);
            restore(GL11.GL_DEPTH_TEST, isDepth);
            restore(GL11.GL_CULL_FACE, isCull);
            restore(GL11.GL_SCISSOR_TEST, isScissor);
        }
    }

    private static void restore(int cap, boolean on) { if (on) GL11.glEnable(cap); else GL11.glDisable(cap); }

    private static void bind(int unit, int texture) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }

    /** Copies the current frame into a texture and leaves it bound on the given unit. */
    private static void grab(int unit, int texture) {
        bind(unit, texture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
    }

    private static void pass(int mode, float amount) {
        GL20.glUniform1i(modeLoc, mode);
        GL20.glUniform1f(amountLoc, amount);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    private static void resize(int w, int h) {
        width = w;
        height = h;
        historyValid = false;
        for (int tex : new int[]{currentTex, historyTex}) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        }
    }

    private static void create() {
        int vs = compile(GL20.GL_VERTEX_SHADER, VERTEX), fs = compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, vs);
        GL20.glAttachShader(p, fs);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(p));
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        GL20.glUseProgram(p);
        GL20.glUniform1i(GL20.glGetUniformLocation(p, "current"), 0);
        GL20.glUniform1i(GL20.glGetUniformLocation(p, "previous"), 1);
        modeLoc = GL20.glGetUniformLocation(p, "mode");
        amountLoc = GL20.glGetUniformLocation(p, "amount");
        vao = GL30.glGenVertexArrays();
        currentTex = GL11.glGenTextures();
        historyTex = GL11.glGenTextures();
        width = height = 0;
        program = p;
    }

    private static int compile(int type, String source) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(s));
        return s;
    }
}
