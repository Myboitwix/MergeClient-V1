package com.mergeclient.pvp;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** Branded replacement for the vanilla title screen, preserving its built-in navigation. */
public final class MergeTitleScreen extends TitleScreen {
    @Override
    protected void init() {
        super.init();
        int buttonY = height / 4 + 134;
        for (var child : children()) {
            if (child instanceof Button vanillaButton) {
                buttonY = Math.max(buttonY, vanillaButton.getY() + vanillaButton.getHeight() + 6);
            }
        }
        buttonY = Math.min(height - 28, buttonY);
        addRenderableWidget(Button.builder(Component.literal("MergeClient PvP"), button ->
                        MergeClientPvP.openPvpMenu())
                .bounds(width / 2 - 100, buttonY, 200, 20)
                .build());
    }
}
