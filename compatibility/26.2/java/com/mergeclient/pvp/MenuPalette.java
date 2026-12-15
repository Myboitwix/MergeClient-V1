package com.mergeclient.pvp;

import java.util.List;

final class MenuPalette {
    static final List<String> NAMES = List.of(
            "Vantablack", "Obsidian", "Carbon", "Blood Red", "Crimson", "Emerald",
            "Ocean Blue", "Arctic", "Pure White", "Monochrome", "Gold", "Midnight");

    record Colors(int panel, int header, int card, int hover, int line, int text, int dim,
                  int dark, int accent, int onText, int offBackground, int offText,
                  int danger, int field) {}

    private MenuPalette() {}

    static Colors forName(String name) {
        return switch (name) {
            case "Obsidian" -> colors(0xFF08090B, 0xFF0D0E11, 0xFF14161A, 0xFF1B1E23, 0xFF2C3037,
                    0xFFEEEEF0, 0xFFADB3BD, 0xFF08090B, 0xFF8995A8, 0xFFEEEEF0, 0xFF202329,
                    0xFFBEC2C9, 0xFFB85555, 0xFF111317);
            case "Carbon" -> colors(0xFF151719, 0xFF1C1F22, 0xFF25292D, 0xFF30353A, 0xFF3D4349,
                    0xFFF1F2F3, 0xFFB4BAC0, 0xFF121416, 0xFF9BA4AC, 0xFFF1F2F3, 0xFF34393E,
                    0xFFD0D3D6, 0xFFD55353, 0xFF202427);
            case "Blood Red" -> colors(0xFF090707, 0xFF120909, 0xFF1A0E0E, 0xFF251212, 0xFF3C1A1A,
                    0xFFF5EDED, 0xFFC4AAAA, 0xFF080606, 0xFFB43B3B, 0xFFF5EDED, 0xFF291313,
                    0xFFD8BFC0, 0xFFFF6464, 0xFF160B0B);
            case "Crimson" -> colors(0xFF080609, 0xFF10080D, 0xFF190D14, 0xFF25111B, 0xFF3A1A29,
                    0xFFF4EDF0, 0xFFC2AAB3, 0xFF080508, 0xFFC01842, 0xFFF4EDF0, 0xFF29131D,
                    0xFFD7C0C8, 0xFFFF6579, 0xFF150B11);
            case "Emerald" -> colors(0xFF060908, 0xFF09120E, 0xFF0F1A14, 0xFF14251C, 0xFF203B2D,
                    0xFFEDF5F0, 0xFFA9BEB1, 0xFF050806, 0xFF26754F, 0xFFEDF5F0, 0xFF17271E,
                    0xFFC2D1C7, 0xFFE45C5C, 0xFF0B1510);
            case "Ocean Blue" -> colors(0xFF06090C, 0xFF09121A, 0xFF0E1B25, 0xFF142634, 0xFF203B4C,
                    0xFFEAF4FA, 0xFFA9C0CE, 0xFF05080B, 0xFF246A94, 0xFFEAF4FA, 0xFF172B39,
                    0xFFC5D5DF, 0xFFE45C5C, 0xFF0A1720);
            case "Arctic" -> colors(0xFFF1F5F8, 0xFFE6EDF2, 0xFFFFFFFF, 0xFFEAF2F8, 0xFFC3CFD8,
                    0xFF18232C, 0xFF596A76, 0xFF101820, 0xFF3B6988, 0xFF18232C, 0xFFDCE4EA,
                    0xFF53616B, 0xFFB83B45, 0xFFF8FAFC);
            case "Pure White" -> colors(0xFFF9F9F9, 0xFFF0F0F0, 0xFFFFFFFF, 0xFFF5F5F5, 0xFFD3D3D3,
                    0xFF171717, 0xFF626262, 0xFF101010, 0xFF666666, 0xFF171717, 0xFFE5E5E5,
                    0xFF555555, 0xFFB83B45, 0xFFFFFFFF);
            case "Monochrome" -> colors(0xFF101010, 0xFF171717, 0xFF202020, 0xFF303030, 0xFF464646,
                    0xFFF5F5F5, 0xFFB9B9B9, 0xFF080808, 0xFFE0E0E0, 0xFFF5F5F5, 0xFF303030,
                    0xFFD0D0D0, 0xFFE35F5F, 0xFF1B1B1B);
            case "Gold" -> colors(0xFF090806, 0xFF131009, 0xFF1C1810, 0xFF282116, 0xFF40351F,
                    0xFFF5F0E4, 0xFFC5B99D, 0xFF080704, 0xFFB38A37, 0xFFF5F0E4, 0xFF302819,
                    0xFFD8CDB2, 0xFFE45C5C, 0xFF17130B);
            case "Midnight" -> colors(0xFF080D18, 0xFF0B1221, 0xFF111B2B, 0xFF17243A, 0xFF26364F,
                    0xFFE8F0FF, 0xFFA9B6CA, 0xFF050911, 0xFF3C5F95, 0xFFE8F0FF, 0xFF1A2639,
                    0xFFC2CDDE, 0xFFE45C5C, 0xFF0D1726);
            default -> colors(0xFF000000, 0xFF030303, 0xFF060606, 0xFF0B0B0B, 0xFF171717,
                    0xFFE8E8E8, 0xFFA0A0A0, 0xFF050505, 0xFF575757, 0xFFE8E8E8, 0xFF1A1A1A,
                    0xFFB9B9B9, 0xFF9E4444, 0xFF050505);
        };
    }

    static int textOnAccent(int accent) {
        double red = linear((accent >> 16) & 255);
        double green = linear((accent >> 8) & 255);
        double blue = linear(accent & 255);
        double luminance = red * 0.2126 + green * 0.7152 + blue * 0.0722;
        return luminance > 0.179 ? 0xFF000000 : 0xFFFFFFFF;
    }

    private static double linear(int value) {
        double channel = value / 255.0;
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    private static Colors colors(int panel, int header, int card, int hover, int line, int text, int dim,
                                 int dark, int accent, int onText, int offBackground, int offText,
                                 int danger, int field) {
        return new Colors(panel, header, card, hover, line, text, dim, dark, accent, onText,
                offBackground, offText, danger, field);
    }
}
