package com.mergeclient.pvp;

final class MenuScale {
    private static final float ENLARGEMENT = 1.10f;

    private MenuScale() {}

    static float effective(int configured, int width, int height, int panelWidth, int panelHeight) {
        int normalized = configured <= 100 ? Math.round(configured * 11.5f) : configured;
        float requested = Math.max(575, Math.min(1000, normalized)) / 1000.0f * ENLARGEMENT;
        float fitX = panelWidth > 0 ? Math.max(0, width - 16) / (float) panelWidth : requested;
        float fitY = panelHeight > 0 ? Math.max(0, height - 16) / (float) panelHeight : requested;
        return Math.max(0.1f, Math.min(requested, Math.min(fitX, fitY)));
    }
}
