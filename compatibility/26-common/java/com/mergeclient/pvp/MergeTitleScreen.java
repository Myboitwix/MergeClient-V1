package com.mergeclient.pvp;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** Branded replacement for the vanilla title screen, preserving its built-in navigation. */
public final class MergeTitleScreen extends TitleScreen {
    @Override
    protected void init() {
        super.init();
        int buttonY = Math.min(height - 52, height / 4 + 134);
        addRenderableWidget(Button.builder(Component.literal("MergeClient PvP"), button ->
                        MergeClientPvP.openPvpMenu())
                .bounds(width / 2 - 100, buttonY, 200, 20)
                .build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Gfx.centered(graphics, "MERGECLIENT", width / 2.0F, height / 4.0F + 13.0F,
                MergeClientPvP.accent(), true);
    }
}
