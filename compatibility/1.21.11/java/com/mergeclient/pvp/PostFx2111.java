package com.mergeclient.pvp;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectPipeline;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.gl.UniformValue;
import net.minecraft.client.render.ProjectionMatrix2;
import net.minecraft.client.util.memory.ObjectPool;
import net.minecraft.util.Identifier;
import org.joml.Vector4f;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class PostFx2111 {
    private static final Identifier HISTORY = Identifier.of(MergeClientPvP.MOD_ID, "history");
    private static final Identifier SWAP = Identifier.of(MergeClientPvP.MOD_ID, "swap");
    private static final Identifier BLUR_SHADER = Identifier.of(MergeClientPvP.MOD_ID, "post/motion_blur");
    private static final Identifier BLIT_SHADER = Identifier.of("minecraft", "post/blit");
    private static final Identifier SCREEN_QUAD = Identifier.of("minecraft", "core/screenquad");
    private static final Map<String, List<UniformValue>> BLIT_UNIFORMS = Map.of(
        "BlitConfig", List.of(new UniformValue.Vec4fValue(new Vector4f(1.0f)))
    );

    private static PostEffectProcessor processor;
    private static ProjectionMatrix2 projectionMatrix;
    private static int strength = -1;
    private static int width = -1;
    private static int height = -1;
    private static boolean broken;

    private PostFx2111() {}

    public static void apply(ObjectPool frameAllocator) {
        if (broken) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!MergeClientPvP.enabled("visual.motion_blur", false)) {
            closeProcessor();
            return;
        }

        int framebufferWidth = client.getFramebuffer().textureWidth;
        int framebufferHeight = client.getFramebuffer().textureHeight;
        if (framebufferWidth <= 0 || framebufferHeight <= 0) return;

        int configuredStrength = Math.max(1, Math.min(85, MergeClientPvP.number("motion_blur.strength", 1)));
        try {
            if (processor == null || configuredStrength != strength
                || framebufferWidth != width || framebufferHeight != height) {
                createProcessor(client, configuredStrength, framebufferWidth, framebufferHeight);
            }
            processor.render(client.getFramebuffer(), frameAllocator);
        } catch (Exception exception) {
            broken = true;
            closeProcessor();
            System.err.println("[MergeClient PvP] Could not apply Minecraft 1.21.11 motion blur: " + exception);
            if (client.player != null) {
                client.player.sendMessage(
                    net.minecraft.text.Text.literal("MergeClient motion blur could not run; see the game log."),
                    true
                );
            }
        }
    }

    private static void createProcessor(MinecraftClient client, int configuredStrength, int framebufferWidth, int framebufferHeight)
        throws ShaderLoader.LoadException {
        closeProcessor();

        Map<Identifier, PostEffectPipeline.Targets> targets = Map.of(
            HISTORY, new PostEffectPipeline.Targets(Optional.empty(), Optional.empty(), true, 0),
            SWAP, new PostEffectPipeline.Targets(Optional.empty(), Optional.empty(), false, 0)
        );
        List<PostEffectPipeline.Pass> passes = List.of(
            new PostEffectPipeline.Pass(
                SCREEN_QUAD,
                BLUR_SHADER,
                List.of(
                    new PostEffectPipeline.TargetSampler("In", PostEffectProcessor.MAIN, false, true),
                    new PostEffectPipeline.TargetSampler("History", HISTORY, false, true)
                ),
                SWAP,
                Map.of("MotionConfig", List.of(new UniformValue.FloatValue(configuredStrength / 100.0f)))
            ),
            new PostEffectPipeline.Pass(
                SCREEN_QUAD,
                BLIT_SHADER,
                List.of(new PostEffectPipeline.TargetSampler("In", SWAP, false, true)),
                PostEffectProcessor.MAIN,
                BLIT_UNIFORMS
            ),
            new PostEffectPipeline.Pass(
                SCREEN_QUAD,
                BLIT_SHADER,
                List.of(new PostEffectPipeline.TargetSampler("In", PostEffectProcessor.MAIN, false, true)),
                HISTORY,
                BLIT_UNIFORMS
            )
        );

        projectionMatrix = new ProjectionMatrix2("MergeClient motion blur", 0.1f, 1000.0f, true);
        Identifier effectId = Identifier.of(MergeClientPvP.MOD_ID, "post/motion_blur_" + configuredStrength);
        processor = PostEffectProcessor.parseEffect(
            new PostEffectPipeline(targets, passes),
            client.getTextureManager(),
            Set.of(PostEffectProcessor.MAIN),
            effectId,
            projectionMatrix
        );
        strength = configuredStrength;
        width = framebufferWidth;
        height = framebufferHeight;
    }

    private static void closeProcessor() {
        if (processor != null) {
            processor.close();
            processor = null;
        }
        if (projectionMatrix != null) {
            projectionMatrix.close();
            projectionMatrix = null;
        }
        strength = -1;
        width = -1;
        height = -1;
    }
}
