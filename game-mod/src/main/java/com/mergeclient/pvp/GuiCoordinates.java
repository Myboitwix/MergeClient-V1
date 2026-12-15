package com.mergeclient.pvp;

final class GuiCoordinates {
    private GuiCoordinates() {}

    static double toUi(double position, int extent, float scale, double offset) {
        return (position - extent * 0.5 - offset) / scale + extent * 0.5;
    }
}
