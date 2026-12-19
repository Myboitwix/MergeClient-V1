package com.mergeclient.pvp;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MenuAndHudEditorHarness {
    public static void main(String[] args) {
        require(MenuPalette.NAMES.size() == 12, "There must be exactly twelve menu themes.");
        require(MenuPalette.NAMES.equals(List.of("Vantablack", "Midnight", "Ocean", "Emerald", "Crimson", "Blood",
                        "Gold", "Arctic", "Monochrome", "Pure White", "Obsidian", "Carbon")),
                "Theme names and order must match the requested identities.");
        Set<Integer> backgrounds = new HashSet<>();
        Set<Integer> accents = new HashSet<>();
        for (String name : MenuPalette.NAMES) {
            MenuPalette.Colors colors = MenuPalette.forName(name);
            backgrounds.add(colors.panel());
            accents.add(colors.accent());
            require(colors.panel() != colors.card(), name + " panel and card colors must differ.");
            require(colors.text() != colors.dim(), name + " text and dim colors must differ.");
            require(contrast(colors.text(), colors.card()) >= 4.5,
                    name + " must keep primary text readable against cards.");
            require(contrast(colors.onText(), colors.card()) >= 4.5,
                    name + " must keep module state text readable against cards.");
            require(contrast(MenuPalette.textOnAccent(colors.accent()), colors.accent()) >= 4.5,
                    name + " must keep accent-button text readable.");
        }
        require(backgrounds.size() == 12, "Themes must have distinct backgrounds.");
        require(accents.size() == 12, "Themes must have distinct accents.");
        require(MenuPalette.forName("Vantablack").equals(MenuPalette.forName("unknown")),
                "Unknown and default themes must fall back to Vantablack.");

        float defaultScale = MenuScale.effective(575, 1920, 1080, 720, 420);
        require(Math.abs(defaultScale - 0.6325f) < 0.00001f, "Default menu scale must apply exactly 1.10.");
        float maximumScale = MenuScale.effective(1000, 1920, 1080, 720, 420);
        require(Math.abs(maximumScale - 1.1f) < 0.00001f, "Maximum menu scale must apply exactly 1.10.");
        float fittedScale = MenuScale.effective(1000, 800, 450, 720, 420);
        require(fittedScale * 720 <= 784.01f && fittedScale * 420 <= 434.01f,
                "Scaled menu must remain within the viewport.");

        int[] left = HudScale.clampPosition(-20, 200, 800, 600, 100, 100);
        require(left[0] == 0 && left[1] == 200, "HUD positions must clamp to the top-left usable edge.");
        int[] right = HudScale.clampPosition(900, 700, 800, 600, 100, 100);
        require(right[0] == 700 && right[1] == 500, "HUD positions must clamp to the bottom-right usable edge.");
        int[] overlap = HudScale.clampPosition(50, 50, 800, 600, 100, 100);
        require(overlap[0] == 50 && overlap[1] == 50,
                "HUD positions must not be displaced to avoid overlapping another element.");
        int[] dragged = HudScale.dragPosition(157, 213, 7, 13, 800, 600, 100, 100);
        require(dragged[0] == 150 && dragged[1] == 200,
                "Dragging must preserve the initial cursor-to-element offset.");
        int[] draggedToEdge = HudScale.dragPosition(799, 599, 7, 13, 800, 600, 100, 100);
        require(draggedToEdge[0] == 700 && draggedToEdge[1] == 500,
                "Dragging must keep the full element reachable at screen edges.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static double contrast(int first, int second) {
        double a = luminance(first), b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(int color) {
        double red = linear((color >> 16) & 255);
        double green = linear((color >> 8) & 255);
        double blue = linear(color & 255);
        return red * 0.2126 + green * 0.7152 + blue * 0.0722;
    }

    private static double linear(int value) {
        double channel = value / 255.0;
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }
}
