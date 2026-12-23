package com.mergeclient.pvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * MergeClient Right Shift menu. Dark card-grid layout in the style of Feather: module cards with an
 * ENABLED / DISABLED bar and a settings icon, category chips, instant search, a waypoint manager
 * and a general settings page. Everything is custom drawn so it animates smoothly.
 */
public final class MergeMenuScreen extends Screen {
    private enum Tab { MODS, WAYPOINTS, SETTINGS, HUD }

    // ------------------------------------------------------------ setting model
    private static final int T_TOGGLE = 0, T_SLIDER = 1, T_COLOR = 2, T_SELECT = 3;
    private record Setting(int type, String label, String key, int min, int max, int def, int div, String suffix, String zeroLabel, List<String> options) {}
    private record Mod(String name, String key, boolean def, String cat, int icon, String desc, List<Setting> settings) {}
    private record Hit(int x, int y, int w, int h, int button, BiConsumer<Double, Double> click, BiConsumer<Double, Double> drag) {}

    private static Setting toggle(String label, String key, boolean def) { return new Setting(T_TOGGLE, label, key, 0, 1, def ? 1 : 0, 1, "", null, List.of()); }
    private static Setting slider(String label, String key, int min, int max, int def, int div, String suffix) { return new Setting(T_SLIDER, label, key, min, max, def, div, suffix, null, List.of()); }
    private static Setting slider(String label, String key, int min, int max, int def, int div, String suffix, String zero) { return new Setting(T_SLIDER, label, key, min, max, def, div, suffix, zero, List.of()); }
    private static Setting color(String label, String key, int def) { return new Setting(T_COLOR, label, key, 0, 0, def, 1, "", null, List.of()); }
    private static Setting select(String label, String key, String... options) { return new Setting(T_SELECT, label, key, 0, 0, 0, 1, "", null, List.of(options)); }
    private static Setting select(String label, String key, List<String> options) { return new Setting(T_SELECT, label, key, 0, 0, 0, 1, "", null, options); }

    private static final String[] CATS = {"ALL", "HUD", "COMBAT", "VISUAL", "MOVEMENT", "WAYPOINTS"};

    private static final List<Mod> MODS = List.of(
            new Mod("FPS Counter", "hud.fps", true, "HUD", 0, "Shows your frames per second.", List.of()),
            new Mod("Ping", "hud.ping", true, "HUD", 1, "Shows your server latency.", List.of()),
            new Mod("Coordinates", "hud.coords", true, "HUD", 2, "Shows your block position.", List.of()),
            new Mod("Direction", "hud.direction", true, "HUD", 3, "Shows the way you are facing.", List.of()),
            new Mod("Keystrokes", "hud.keystrokes", true, "HUD", 4, "Standard WASD, SPACE, LMB and RMB key display with live CPS.", List.of(
                    toggle("Show mouse buttons", "hud.keystrokes.mouse", true),
                    toggle("Show click counters", "hud.keystrokes.cps", true),
                    color("Pressed key color", "hud.keystrokes.pressed_color", MergeClientPvP.DEFAULT_ACCENT),
                    color("Key label color", "hud.keystrokes.text_color", 0xFFFFFFFF),
                    slider("Keystrokes scale", "hud.keystrokes.scale", 25, 200, 100, 1, "%"),
                    slider("Key fill opacity", "hud.keystrokes.opacity", 0, 100, 0, 1, "%"),
                    select("Key style", "hud.keystrokes.style", "flat", "keycap"))),
            new Mod("Armor Status", "hud.armor", true, "HUD", 5, "Equipped armor icons with individual durability.", List.of(
                    select("Layout", "hud.armor.layout", "horizontal", "vertical"))),
            new Mod("Potion Effects", "hud.potions", true, "HUD", 23, "Icon grid of active effects with level and time.", List.of()),
            new Mod("Saturation Indicator", "hud.saturation", true, "HUD", 17, "AppleSkin-style gold outline over the vanilla food icons.", List.of()),
            new Mod("Health Display", "hud.health", false, "HUD", 20, "Shows your current and maximum health.", List.of()),
            new Mod("Hunger Display", "hud.hunger", false, "HUD", 21, "Shows your current food level out of 20.", List.of()),
            new Mod("Held Item", "hud.held_item", false, "HUD", 22, "Shows the selected hotbar item and its stack count.", List.of()),
            new Mod("Clock Display", "hud.clock", false, "HUD", 24, "Shows the current local time.", List.of()),
            new Mod("Memory Usage", "hud.memory", false, "HUD", 25, "Shows live JVM heap usage from the Minecraft process.", List.of()),
            new Mod("Session Timer", "hud.session", false, "HUD", 12, "Shows elapsed time since Minecraft joined this modded session.", List.of()),
            new Mod("World Time", "hud.world_time", false, "HUD", 13, "Shows the in-game world time.", List.of()),
            new Mod("CPS Counter", "hud.cps", true, "COMBAT", 7, "Left and right clicks per second.", List.of()),
            new Mod("Combo Counter", "hud.combo", true, "COMBAT", 8, "Consecutive hits on a target.", List.of()),
            new Mod("Reach Display", "hud.reach", false, "COMBAT", 9, "Distance to the entity you are aiming at.", List.of()),
            new Mod("Target Information", "hud.target_info", false, "COMBAT", 9, "Shows the aimed-at entity and its health when available.", List.of()),
            new Mod("Hit Color", "visual.hit_color", false, "COMBAT", 10, "Outlines the last living entity you hit using your selected color.",
                    List.of(color("Hit tint", "visual.hit_color_value", 0xFFFF4F72))),
            new Mod("Crosshair", "hud.custom_crosshair", false, "VISUAL", 11, "Fully custom crosshair.",
                    List.of(slider("Gap", "crosshair.gap", 0, 12, 4, 1, "px"),
                            slider("Length", "crosshair.length", 1, 16, 5, 1, "px"),
                            slider("Thickness", "crosshair.thickness", 1, 4, 1, 1, "px"),
                            color("Color", "crosshair.color", 0xFF62B8FF))),
            new Mod("Zoom", "visual.zoom", true, "VISUAL", 12, "Hold Z to zoom. Scroll while zooming to adjust.",
                    List.of(slider("Zoom level", "zoom.level10", 15, 150, 35, 10, "x"),
                            slider("Smoothness", "zoom.speed", 4, 30, 12, 1, ""),
                            toggle("Scroll to adjust zoom", "zoom.scroll", true),
                            toggle("Hide hand while zooming", "zoom.hide_hand", true))),
            new Mod("Full Bright", "visual.fullbright", false, "VISUAL", 13, "See clearly in the dark. Key: B.", List.of()),
            new Mod("Freelook", "visual.freelook", true, "VISUAL", 14, "Hold Left Alt to look around. Some servers ban this.", List.of()),
            new Mod("Toggle Sprint", "movement.toggle_sprint", false, "MOVEMENT", 18, "Hold forward to keep sprinting.", List.of()),
            new Mod("Waypoints", "waypoints.enabled", true, "WAYPOINTS", 19, "Markers with name and distance in the world.",
                    List.of(toggle("Save a waypoint when you die", "waypoints.death", true),
                            toggle("Show light beam", "waypoints.beam", false),
                            slider("Beam height", "waypoint.beam_height", 16, 512, 256, 1, "m"),
                            slider("Max distance", "waypoint.max_distance", 0, 5000, 0, 1, "m", "Unlimited")))
    );

    private static final List<Setting> GENERAL = List.of(
            color("Accent color", "ui.accent", MergeClientPvP.DEFAULT_ACCENT),
            select("Menu theme", "ui.theme", MenuPalette.NAMES),
            toggle("Anchor HUD to the right", "hud.right", false),
            toggle("Dark background behind HUD text", "hud.background", false),
            slider("HUD scale", "hud.scale", 25, 230, 75, 1, "%"),
            slider("Right Shift menu scale", "ui.menu_scale", 575, 1000, 900, 10, "%"));

    private static final int[] THEME_ACCENTS = MenuPalette.NAMES.stream()
            .mapToInt(name -> MenuPalette.forName(name).accent()).toArray();
    private static final int[] UI_PALETTE = {
            0xFFB36BFF, 0xFF914DDB, 0xFFCB8DFF, 0xFF7C3AED,
            0xFFAD75F0, 0xFFE0B7FF, 0xFF6741A5, 0xFFF2F3F5
    };

    // ------------------------------------------------------------ palette
    private int PANEL, HEADER, CARD, CARD_HOVER, LINE, TXT, DIM, DARK, ON_BG, ON_TXT,
            OFF_BG, OFF_TXT, DANGER, FIELD;

    // ------------------------------------------------------------ state
    private Tab tab = Tab.MODS;
    private String cat = "ALL";
    private Mod openMod = null;
    private String searchComponent = "";
    private int selectedWp = -1;
    private int scroll = 0, maxScroll = 0;
    private float scrollAnim = 0f;
    private float dt = 0.016f;
    private long lastNanos = System.nanoTime();
    private final long openedAt = System.currentTimeMillis();
    private long closingAt;
    private boolean closing;
    private final Map<String, Float> anim = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private Hit activeDrag = null;
    private String hoverDesc = null;
    private int accent = MergeClientPvP.DEFAULT_ACCENT;
    private String appliedTheme;
    private int appliedCustomAccent;
    private boolean renderingDisabled;
    private static boolean renderFailureReported;

    private EditBox search, wpName, wpX, wpY, wpZ, wpHex;
    // geometry (computed in init)
    private int px, py, pw, ph, cx0, cx1, cy0, cy1, cw;

    public MergeMenuScreen() { super(Component.literal("MergeClient")); }

    @Override public void onClose() {
        if (!closing) {
            closing = true;
            closingAt = System.currentTimeMillis();
        }
    }

    private void drawSelectRow(GuiGraphicsExtractor c, Setting s, int y, int right, int top, int bottom) {
        String current = MergeClientPvP.OPTIONS.getProperty(s.key(), s.options().get(0));
        int index = s.options().indexOf(current);
        if (index < 0) index = 0;
        int bx = right - 112, by = y + 5, bw = 112, bh = 14;
        rrBorder(c, bx, by, bw, bh, mix(LINE, accent, 0.6f), FIELD);
        ctext(c, s.options().get(index).toUpperCase(Locale.ROOT) + "  v", bx + bw / 2, by + 3, TXT, false);
        hitClip(bx, by, bw, bh, top, bottom, (a, b) -> {
            int currentIndex = s.options().indexOf(MergeClientPvP.OPTIONS.getProperty(s.key(), s.options().get(0)));
            String nextValue = s.options().get((currentIndex + 1 + s.options().size()) % s.options().size());
            MergeClientPvP.OPTIONS.setProperty(s.key(), nextValue);
            if ("ui.theme".equals(s.key()))
                MergeClientPvP.OPTIONS.setProperty("ui.accent", Integer.toString(MenuPalette.forName(nextValue).accent()));
            MergeClientPvP.saveConfig();
        });
    }

    private void drawWaypointsResponsive(GuiGraphicsExtractor c, int mx, int my) {
        var mc = Minecraft.getInstance();

        boolean compactEntry = cw < 470;
        int entryH = compactEntry ? 46 : 26;
        rrBorder(c, cx0, cy0, cw, entryH, LINE, CARD);
        int addW = 70, addX = cx1 - 6 - addW;
        int addY = cy0 + 5;
        if (compactEntry) {
            int nameW = Math.max(80, cw - 92);
            int coordW = Math.max(48, (cw - 24) / 3);
            fieldBg(c, wpName, cx0 + 6, cy0 + 5, nameW, 16);
            fieldBg(c, wpX, cx0 + 6, cy0 + 26, coordW, 16);
            fieldBg(c, wpY, cx0 + 12 + coordW, cy0 + 26, coordW, 16);
            fieldBg(c, wpZ, cx0 + 18 + coordW * 2, cy0 + 26,
                    Math.max(48, cw - 24 - (coordW + 6) * 2), 16);
        } else {
            fieldBg(c, wpName, cx0 + 6, cy0 + 5, 104, 16);
            fieldBg(c, wpX, cx0 + 118, cy0 + 5, 52, 16);
            fieldBg(c, wpY, cx0 + 176, cy0 + 5, 52, 16);
            fieldBg(c, wpZ, cx0 + 234, cy0 + 5, 52, 16);
        }
        boolean addHover = in(mx, my, addX, addY, addW, 16);
        float ah = an("wpadd", addHover ? 1f : 0f, 18f);
        rr(c, addX, addY, addW, 16, mix(accent, 0xFFFFFFFF, ah * 0.18f));
        ctext(c, "+ ADD", addX + addW / 2, addY + 4, MenuPalette.textOnAccent(accent), false);
        hit(addX, addY, addW, 16, (a, b) -> addWaypointFromFields(mc));
        if (!compactEntry && cw > 560) text(c, "Empty XYZ = your position", cx0 + 294, cy0 + 9, DIM, false);

        int top = cy0 + entryH + 6, bottom = cy1 - 24;
        List<MergeClientPvP.Waypoint> wps = MergeClientPvP.WAYPOINTS;
        int rowH = 26, gap = 4;
        int contentH = wps.size() * (rowH + gap) - gap;
        maxScroll = Math.max(0, contentH - (bottom - top));
        clampScroll();
        int off = Math.round(scrollAnim);
        c.enableScissor(cx0 - 2, top, cx1 + 4, bottom);
        for (int i = 0; i < wps.size(); i++) {
            int y = top + i * (rowH + gap) - off;
            if (y + rowH < top || y > bottom) continue;
            drawWaypointRow(c, wps.get(i), i, y, rowH, mx, my, top, bottom, mc);
        }
        c.disableScissor();
        if (wps.isEmpty()) {
            ctext(c, "No waypoints yet.", (cx0 + cx1) / 2, top + 36, TXT, false);
            ctext(c, ellipsize("Name one above and press + ADD to save your position, or type XYZ.", cw - 20),
                    (cx0 + cx1) / 2, top + 50, DIM, false);
        }

        int sy = cy1 - 20;
        c.fill(cx0, sy - 3, cx1, sy - 2, LINE);
        boolean has = selectedWp >= 0 && selectedWp < wps.size();
        text(c, "COLOR", cx0, sy + 4, has ? DIM : 0xFF5A5D66, false);
        fieldBg(c, wpHex, cx0 + 90, sy + 0, 70, 16);
        int ax = cx0 + 166, aw = 52;
        boolean hv = has && in(mx, my, ax, sy, aw, 16);
        float h = an("wpapply", hv ? 1f : 0f, 18f);
        rrBorder(c, ax, sy, aw, 16, has ? mix(LINE, accent, h) : LINE, has ? mix(CARD, CARD_HOVER, h) : 0xFF18191D);
        ctext(c, "APPLY", ax + aw / 2, sy + 4, has ? TXT : 0xFF5A5D66, false);
        hit(ax, sy, aw, 16, (a, b) -> applyHex(mc));
        int saveX = ax + aw + 6, saveW = 48;
        if (has) {
            boolean saveHover = in(mx, my, saveX, sy, saveW, 16);
            float saveAnim = an("wpsave", saveHover ? 1f : 0f, 18f);
            rrBorder(c, saveX, sy, saveW, 16, mix(LINE, accent, saveAnim),
                    mix(CARD, CARD_HOVER, saveAnim));
            ctext(c, "SAVE", saveX + saveW / 2, sy + 4, TXT, false);
            hit(saveX, sy, saveW, 16, (a, b) -> saveWaypointFromFields(mc));
        }
        if (has && cw > 430) {
            var wp = wps.get(selectedWp);
            text(c, ellipsize(wp.name(), cx1 - (saveX + saveW + 12)), saveX + saveW + 12, sy + 4, wp.color(), false);
        } else if (!wps.isEmpty() && cw > 430) {
            text(c, "Select a waypoint to edit it.", saveX + saveW + 12, sy + 4, DIM, false);
        }
    }

    public boolean isTyping() {
        for (EditBox f : new EditBox[]{search, wpName, wpX, wpY, wpZ, wpHex}) if (f != null && f.isFocused()) return true;
        return false;
    }

    // ------------------------------------------------------------ layout / widgets
    @Override protected void init() {
        pw = Math.max(0, Math.min(width - 28, Math.min(1100, Math.round(width * 0.58f))));
        ph = Math.max(0, Math.min(height - 24, Math.min(700, Math.round(height * 0.68f))));
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx0 = px + 12; cx1 = px + pw - 12; cw = cx1 - cx0;
        cy0 = py + (compactHeader() ? 60 : 40); cy1 = py + ph - 26;
        clearWidgets();
        search = wpName = wpX = wpY = wpZ = wpHex = null;
        hits.clear();
        activeDrag = null;

        if (tab == Tab.MODS && openMod == null) {
            search = field(searchX(), py + (compactHeader() ? 30 : 9), searchWidth(), 16,
                    compactHeader() ? "Search..." : "Search mods...", 40);
            search.setValue(searchComponent);
            search.setResponder(s -> { searchComponent = s; scroll = 0; });
        } else if (tab == Tab.WAYPOINTS) {
            var mc = Minecraft.getInstance();
            if (cw < 470) {
                int nameW = Math.max(80, cw - 92);
                int coordW = Math.max(48, (cw - 24) / 3);
                wpName = field(cx0 + 6, cy0 + 5, nameW, 16, "Waypoint name", 24);
                wpX = coordField(cx0 + 6, cy0 + 26, coordW, "X", mc == null || mc.player == null ? null : mc.player.getBlockX());
                wpY = coordField(cx0 + 12 + coordW, cy0 + 26, coordW, "Y", mc == null || mc.player == null ? null : mc.player.getBlockY());
                wpZ = coordField(cx0 + 18 + coordW * 2, cy0 + 26,
                        Math.max(48, cw - 24 - (coordW + 6) * 2), "Z",
                        mc == null || mc.player == null ? null : mc.player.getBlockZ());
            } else {
                wpName = field(cx0 + 6, cy0 + 5, 104, 16, "Waypoint name", 24);
                wpX = coordField(cx0 + 118, cy0 + 5, 52, "X", mc == null || mc.player == null ? null : mc.player.getBlockX());
                wpY = coordField(cx0 + 176, cy0 + 5, 52, "Y", mc == null || mc.player == null ? null : mc.player.getBlockY());
                wpZ = coordField(cx0 + 234, cy0 + 5, 52, "Z", mc == null || mc.player == null ? null : mc.player.getBlockZ());
            }
            wpHex = field(cx0 + 96, cy1 - 18, 62, 16, "#RRGGBB", 7);
            if (selectedWp >= 0 && selectedWp < MergeClientPvP.WAYPOINTS.size())
                wpHex.setValue(String.format("#%06X", MergeClientPvP.WAYPOINTS.get(selectedWp).color() & 0xFFFFFF));
        }
    }

    /** Component field placed inside a custom drawn background rectangle (x, y, w, h describe that rectangle). */
    private EditBox field(int x, int y, int w, int h, String placeholder, int maxLen) {
        EditBox f = new EditBox(font, x + 5, y + (h - 8) / 2, w - 10, 10, Component.literal(placeholder));
        f.setBordered(false);
        f.setHint(Component.literal(placeholder));
        f.setMaxLength(maxLen);
        addRenderableWidget(f);
        return f;
    }

    private EditBox coordField(int x, int y, int w, String hint, Integer current) {
        EditBox f = field(x, y, w, 16, current == null ? hint : String.valueOf(current), 20);
        return f;
    }

    private void rebuild() { init(); }

    private boolean compactHeader() { return pw < 500; }
    private int searchWidth() { return compactHeader() ? 64 : 106; }
    private int searchX() { return px + pw - (compactHeader() ? 12 : 36) - searchWidth(); }
    private int headerHeight() { return compactHeader() ? 54 : 34; }

    /** Global scale for the complete Right Shift interface; defaults to 50%. */
    private float menuScale() {
        return MenuScale.effective(MergeClientPvP.number("ui.menu_scale", 900), width, height, pw, ph);
    }

    private void applyTheme() {
        String themeName = MergeClientPvP.OPTIONS.getProperty("ui.theme", "Vantablack");
        int customAccent = MergeClientPvP.OPTIONS.containsKey("ui.accent") ? MergeClientPvP.accent() : 0;
        if (themeName.equals(appliedTheme) && customAccent == appliedCustomAccent) return;
        MenuPalette.Colors colors = MenuPalette.forName(themeName);
        PANEL = colors.panel();
        HEADER = colors.header();
        CARD = colors.card();
        CARD_HOVER = colors.hover();
        LINE = colors.line();
        TXT = colors.text();
        DIM = colors.dim();
        DARK = colors.dark();
        ON_BG = colors.accent();
        ON_TXT = colors.onText();
        OFF_BG = colors.offBackground();
        OFF_TXT = colors.offText();
        DANGER = colors.danger();
        FIELD = colors.field();
        accent = customAccent != 0 ? customAccent : colors.accent();
        appliedTheme = themeName;
        appliedCustomAccent = customAccent;
    }

    private double toUiX(double x) {
        float scale = menuScale();
        return GuiCoordinates.toUi(x, width, scale, 0.0);
    }

    private double toUiY(double y) {
        float scale = menuScale();
        return GuiCoordinates.toUi(y, height, scale, animationOffsetY());
    }

    private double animationOffsetY() {
        long start = closing ? closingAt : openedAt;
        float progress = Math.min(1f, (System.currentTimeMillis() - start) / 180f);
        float eased = 1f - (1f - progress) * (1f - progress) * (1f - progress);
        float visible = closing ? 1f - eased : eased;
        return menuScale() * (1f - visible) * 16f;
    }

    private void setTab(Tab t) {
        tab = t; openMod = null; scroll = 0; scrollAnim = 0; selectedWp = -1;
        rebuild();
    }

    // ------------------------------------------------------------ drawing helpers
    private static void rr(GuiGraphicsExtractor c, int x, int y, int w, int h, int col) {
        Gfx.round(c, x, y, w, h, Math.min(4, Math.min(w, h) / 3), col);
    }

    private static void rrBorder(GuiGraphicsExtractor c, int x, int y, int w, int h, int border, int fill) {
        rr(c, x, y, w, h, border);
        rr(c, x + 1, y + 1, w - 2, h - 2, fill);
    }

    private static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = 0;
        for (int s = 24; s >= 0; s -= 8) {
            int ca = (a >> s) & 255, cb = (b >> s) & 255;
            r |= (((int) (ca + (cb - ca) * t)) & 255) << s;
        }
        return r;
    }

    private static int alpha(int col, int a) { return (col & 0xFFFFFF) | (a << 24); }

    private int tw(String s) { return Gfx.width(s, false); }

    private void text(GuiGraphicsExtractor c, String s, float x, float y, int col, boolean bold) { Gfx.text(c, s, x, y, col, bold); }

    private void ctext(GuiGraphicsExtractor c, String s, int cx, int y, int col, boolean bold) { Gfx.centered(c, s, cx, y, col, bold); }

    private static String ellipsize(String value, int width) {
        if (width <= 0) return "";
        if (Gfx.width(value, false) <= width) return value;
        int end = value.length();
        while (end > 0) {
            end = value.offsetByCodePoints(0, value.codePointCount(0, end) - 1);
            String shortened = value.substring(0, end) + "...";
            if (Gfx.width(shortened, false) <= width) return shortened;
        }
        return "";
    }

    private float an(String id, float target, float speed) {
        float v = anim.getOrDefault(id, target);
        v += (target - v) * Math.min(1f, speed * dt);
        if (Math.abs(target - v) < 0.003f) v = target;
        anim.put(id, v);
        return v;
    }

    private void hit(int x, int y, int w, int h, BiConsumer<Double, Double> click) { hits.add(new Hit(x, y, w, h, -1, click, null)); }
    private void hitDrag(int x, int y, int w, int h, BiConsumer<Double, Double> click, BiConsumer<Double, Double> drag) { hits.add(new Hit(x, y, w, h, -1, click, drag)); }

    /** Registers a hit rectangle clipped to a vertical viewport so scrolled-away items cannot steal clicks. */
    private void hitClip(int x, int y, int w, int h, int top, int bottom, BiConsumer<Double, Double> click) {
        int y0 = Math.max(y, top), y1 = Math.min(y + h, bottom);
        if (y1 > y0) hits.add(new Hit(x, y0, w, y1 - y0, -1, click, null));
    }
    private void hitClipButton(int x, int y, int w, int h, int top, int bottom, int button, BiConsumer<Double, Double> click) {
        int y0 = Math.max(y, top), y1 = Math.min(y + h, bottom);
        if (y1 > y0) hits.add(new Hit(x, y0, w, y1 - y0, button, click, null));
    }

    private void hitDragClip(int x, int y, int w, int h, int top, int bottom, BiConsumer<Double, Double> click, BiConsumer<Double, Double> drag) {
        int y0 = Math.max(y, top), y1 = Math.min(y + h, bottom);
        if (y1 > y0) hits.add(new Hit(x, y0, w, y1 - y0, -1, click, drag));
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        scrollAnim += (scroll - scrollAnim) * Math.min(1f, 18f * dt);
        if (Math.abs(scroll - scrollAnim) < 0.4f) scrollAnim = scroll;
    }

    private void scrollbar(GuiGraphicsExtractor c, int x, int top, int bottom, int contentH) {
        int viewH = bottom - top;
        if (contentH <= viewH) return;
        int barH = Math.max(16, viewH * viewH / contentH);
        int barY = top + (int) ((viewH - barH) * (scrollAnim / (float) Math.max(1, maxScroll)));
        c.fill(x, top, x + 2, bottom, OFF_BG);
        c.fill(x, barY, x + 2, barY + barH, alpha(accent, 200));
    }

    // ------------------------------------------------------------ render
    @Override
    public void extractRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        if (renderingDisabled) return;
        try {
            extractMenuRenderState(c, mx, my, delta);
            if (closing && System.currentTimeMillis() - closingAt >= 180)
                Minecraft.getInstance().gui.setScreen(null);
        } catch (Throwable error) {
            renderingDisabled = true;
            if (!renderFailureReported) {
                renderFailureReported = true;
                System.err.println("[MergeClient PvP] Custom menu rendering disabled after an error; vanilla gameplay will continue.");
                error.printStackTrace(System.err);
            }
            Minecraft.getInstance().gui.setScreen(null);
        }
    }

    private void extractMenuRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        applyTheme();
        mx = (int) Math.round(toUiX(mx));
        my = (int) Math.round(toUiY(my));
        long now = System.nanoTime();
        dt = Math.min(0.05f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        hits.clear();
        hoverDesc = null;

        long animationStart = closing ? closingAt : openedAt;
        float p = Math.min(1f, (System.currentTimeMillis() - animationStart) / 180f);
        float eased = 1f - (1f - p) * (1f - p) * (1f - p);
        float e = closing ? 1f - eased : eased;

        // backdrop: soft vignette gradient, no vanilla blur so it never covers the panel
        c.fillGradient(0, 0, width, height, alpha(0x000000, (int) (130 * e)), alpha(0x000000, (int) (175 * e)));

        var m = c.pose();
        boolean pushed = false;
        try {
            RenderCompat.push(m);
            pushed = true;
            float uiScale = menuScale();
            RenderCompat.translate(m, width * 0.5f, height * 0.5f, 0f);
            RenderCompat.scale(m, uiScale, uiScale, 1f);
            RenderCompat.translate(m, -width * 0.5f, -height * 0.5f, 0f);
            RenderCompat.translate(m, 0f, (1f - e) * 16f, 0f);

            // panel
            Gfx.round(c, px - 1, py - 1, pw + 2, ph + 2, 8, alpha(LINE, (int) (255 * e)));
            Gfx.round(c, px, py, pw, ph, 7, PANEL);
            Gfx.round(c, px + 1, py + 1, pw - 2, headerHeight() - 1, 6, HEADER);
            c.fill(px + 1, py + headerHeight(), px + pw - 1, py + headerHeight() + 1, LINE);

            drawHeader(c, mx, my);
            if (tab == Tab.MODS) drawMods(c, mx, my);
            else if (tab == Tab.WAYPOINTS) drawWaypointsResponsive(c, mx, my);
            else drawSettingsTab(c, mx, my);
            drawFooter(c, mx, my);

            // text fields (drawn by hand so the vanilla background blur is never applied over the panel)
            for (EditBox f : new EditBox[]{search, wpName, wpX, wpY, wpZ, wpHex}) {
                if (f == null) continue;
                drawField(c, f);
            }
        } finally {
            if (pushed) RenderCompat.pop(m);
        }
    }

    /** Draws a text field with the smooth font. The vanilla widget still handles all keyboard input. */
    private void drawField(GuiGraphicsExtractor c, EditBox f) {
        String value = f.getValue();
        int x = f.getX(), y = f.getY(), w = f.getWidth();
        boolean focus = f.isFocused();
        c.enableScissor(x, y - 3, x + w + 1, y + 12);
        if (value.isEmpty() && !focus) {
            text(c, f.getMessage().getString(), x, y, DIM, false);
        } else {
            int cursor = Math.max(0, Math.min(value.length(), f.getCursorPosition()));
            int before = tw(value.substring(0, cursor));
            int shift = Math.max(0, before - w + 2);
            text(c, value, x - shift, y, TXT, false);
            if (focus && System.currentTimeMillis() / 500 % 2 == 0) c.fill(x - shift + before, y - 1, x - shift + before + 1, y + 9, TXT);
        }
        c.disableScissor();
    }

    private void fieldBg(GuiGraphicsExtractor c, EditBox f, int bx, int by, int bw, int bh) {
        boolean focus = f != null && f.isFocused();
        rrBorder(c, bx, by, bw, bh, focus ? accent : LINE, FIELD);
        if (f != null) hit(bx, by, bw, bh, (a, b) -> { setFocused(f); f.setCursorPosition(f.getValue().length()); });
    }

    private void drawHeader(GuiGraphicsExtractor c, int mx, int my) {
        boolean compact = compactHeader();
        // Use the same real MergeClient app icon as the desktop launcher.
        rr(c, px + 12, py + 9, 18, 18, 0xFF101116);
        c.blit(RenderPipelines.GUI_TEXTURED, Identifier.parse(MergeClientPvP.MOD_ID + ":textures/gui/mergeclient-icon.png"),
                px + 13, py + 10, 0f, 0f, 16, 16, 512, 512);
        text(c, "MergeClient", px + 36, py + 13, TXT, true);

        // tabs
        String[] names = compact ? new String[]{"MODS", "WPS", "SETTINGS", "HUD"}
                : new String[]{"MODS", "WAYPOINTS", "SETTINGS", "CUSTOMIZE HUD"};
        Tab[] tabs = {Tab.MODS, Tab.WAYPOINTS, Tab.SETTINGS, Tab.HUD};
        int x = compact ? px + 12 : px + 126;
        int tabY = compact ? py + 30 : py + 9;
        for (int i = 0; i < names.length; i++) {
            int w = Gfx.width(names[i], true) + 18;
            boolean sel = tab == tabs[i];
            boolean hover = in(mx, my, x, tabY, w, 17);
            float s = an("tab" + i, sel ? 1f : 0f, 16f);
            float h = an("tabh" + i, hover ? 1f : 0f, 18f);
            if (s > 0.01f || h > 0.01f) rr(c, x, tabY, w, 17, mix(HEADER, alpha(accent, 255), Math.max(s * 0.28f, h * 0.10f)));
            ctext(c, names[i], x + w / 2, tabY + 4, mix(DIM, TXT, Math.max(s, h)), true);
            if (!compact) c.fill(x + 4, py + 33, x + w - 4, py + 35, alpha(accent, (int) (255 * s)));
            final Tab target = tabs[i];
            hit(x, tabY, w, 17, (a, b) -> {
                if (target == Tab.HUD) Minecraft.getInstance().gui.setScreen(new HudEditorScreen());
                else if (tab != target) setTab(target);
            });
            x += w + 4;
        }

        // close
        boolean hc = in(mx, my, px + pw - 28, py + 9, 16, 16);
        float ch = an("close", hc ? 1f : 0f, 18f);
        rr(c, px + pw - 28, py + 9, 16, 16, mix(OFF_BG, DANGER, ch * 0.85f));
        ctext(c, "×", px + pw - 20, py + 13, mix(DIM, TXT, ch), false);
        hit(px + pw - 28, py + 9, 16, 16, (a, b) -> onClose());

        // search background (field is created in init)
        if (search != null) fieldBg(c, search, searchX(), py + (compact ? 30 : 9), searchWidth(), 16);
    }

    private void drawFooter(GuiGraphicsExtractor c, int mx, int my) {
        int fy = py + ph - 20;
        c.fill(px + 1, fy - 1, px + pw - 1, fy, LINE);
        String left = hoverDesc != null ? hoverDesc : "Right Shift to close  ·  Z zoom  ·  B full bright  ·  Alt freelook  ·  v" + MergeClientPvP.VERSION;
        text(c, left, px + 12, fy + 6, hoverDesc != null ? TXT : DIM, false);
        String label = "HUD EDITOR";
        int w = tw(label) + 16;
        int bx = px + pw - 12 - w;
        boolean hover = in(mx, my, bx, fy + 3, w, 14);
        float h = an("hudedit", hover ? 1f : 0f, 18f);
        rrBorder(c, bx, fy + 3, w, 14, mix(LINE, accent, h), mix(CARD, CARD_HOVER, h));
        ctext(c, label, bx + w / 2, fy + 6, mix(DIM, TXT, h), false);
        hit(bx, fy + 3, w, 14, (a, b) -> Minecraft.getInstance().gui.setScreen(new HudEditorScreen()));
    }

    // ------------------------------------------------------------ MODS tab
    private List<Mod> filtered() {
        List<Mod> out = new ArrayList<>();
        String q = searchComponent.toLowerCase(Locale.ROOT).trim();
        for (Mod mod : MODS) {
            if (!cat.equals("ALL") && !mod.cat().equals(cat)) continue;
            if (!q.isEmpty() && !mod.name().toLowerCase(Locale.ROOT).contains(q) && !mod.desc().toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(mod);
        }
        return out;
    }

    private void drawMods(GuiGraphicsExtractor c, int mx, int my) {
        if (openMod != null) { drawModSettings(c, mx, my); return; }

        // Wrap category chips rather than letting navigation overlap the panel edge on narrow windows.
        int x = cx0, chipY = cy0, chipRows = 1;
        for (String name : CATS) {
            int w = Math.min(tw(name) + 14, cw);
            if (x > cx0 && x + w > cx1) {
                x = cx0;
                chipY += 18;
                chipRows++;
            }
            boolean sel = name.equals(cat);
            boolean hover = in(mx, my, x, chipY, w, 14);
            float s = an("cat" + name, sel ? 1f : 0f, 16f);
            float h = an("cath" + name, hover ? 1f : 0f, 18f);
            rr(c, x, chipY, w, 14, mix(mix(CARD, CARD_HOVER, h), accent, s));
            ctext(c, name, x + w / 2, chipY + 3, mix(mix(DIM, TXT, h), MenuPalette.textOnAccent(accent), s), false);
            final String target = name;
            hit(x, chipY, w, 14, (a, b) -> { cat = target; scroll = 0; scrollAnim = 0; });
            x += w + 4;
        }

        int top = cy0 + chipRows * 18 + 2, bottom = cy1;
        List<Mod> list = filtered();
        int gap = 8;
        int cols = 2;
        int cardW = (cw - gap * (cols - 1)) / cols, cardH = 68;
        int rows = (list.size() + cols - 1) / cols;
        int contentH = rows * (cardH + gap) - gap;
        maxScroll = Math.max(0, contentH - (bottom - top));
        clampScroll();
        int off = Math.round(scrollAnim);

        c.enableScissor(cx0 - 2, top, cx1 + 4, bottom);
        for (int i = 0; i < list.size(); i++) {
            int col = i % cols, row = i / cols;
            int cx = cx0 + col * (cardW + gap);
            int cy = top + row * (cardH + gap) - off;
            if (cy + cardH < top || cy > bottom) continue;
            drawCard(c, list.get(i), cx, cy, cardW, cardH, mx, my, top, bottom);
        }
        c.disableScissor();

        if (list.isEmpty()) ctext(c, "No modules match your search.", (cx0 + cx1) / 2, top + 40, DIM, false);
    }

    private void drawCard(GuiGraphicsExtractor c, Mod mod, int x, int y, int w, int h, int mx, int my, int top, int bottom) {
        boolean on = MergeClientPvP.enabled(mod.key(), mod.def());
        boolean hover = in(mx, my, x, y, w, h) && my >= top && my < bottom;
        float hv = an("card" + mod.key(), hover ? 1f : 0f, 16f);
        float ov = an("on" + mod.key(), on ? 1f : 0f, 14f);
        if (hover) hoverDesc = mod.desc();

        rrBorder(c, x, y, w, h, mix(LINE, alpha(accent, 255), hv * 0.75f), mix(CARD, CARD_HOVER, hv));
        hitClipButton(x, y, w, h, top, bottom, InputConstants.MOUSE_BUTTON_LEFT,
                (a, b) -> MergeClientPvP.setEnabled(mod.key(), !MergeClientPvP.enabled(mod.key(), mod.def())));
        if (!mod.settings().isEmpty()) {
            hitClipButton(x, y, w, h, top, bottom, InputConstants.MOUSE_BUTTON_RIGHT, (a, b) -> {
                openMod = mod; scroll = 0; scrollAnim = 0; rebuild();
            });
        }
        Gfx.round(c, x + 9, y + 10, 28, 28, 6, mix(CARD_HOVER, alpha(accent, 70), ov));
        Gfx.icon(c, mod.icon(), x + 23, y + 14, mix(DIM, TXT, ov));
        int textX = x + 45;
        text(c, ellipsize(mod.name(), Math.max(32, w - 58)), textX, y + 11, TXT, true);
        drawCardDescription(c, mod.desc(), textX, y + 27, Math.max(32, w - 58));

        boolean configurable = !mod.settings().isEmpty();
        int by = y + h - 21;
        int sx = x + w - 50, sy = by + 2;
        rr(c, sx, sy, 42, 14, mix(OFF_BG, ON_BG, ov));
        rr(c, sx + 2 + Math.round(ov * 26), sy + 2, 10, 10, 0xFFFFFFFF);
        text(c, on ? "ON" : "OFF", x + 10, by + 4, mix(OFF_TXT, ON_TXT, ov), true);
        hitClip(sx - 3, sy - 2, 48, 18, top, bottom,
                (a, b) -> MergeClientPvP.setEnabled(mod.key(), !MergeClientPvP.enabled(mod.key(), mod.def())));

        if (configurable) {
            int gx = sx - 20;
            boolean gh = hover && in(mx, my, gx, by, 16, 16);
            rr(c, gx, by, 16, 16, gh ? mix(OFF_BG, accent, 0.35f) : OFF_BG);
            Gfx.gear(c, gx + 1, by + 2, gh ? 0xFFFFFFFF : OFF_TXT);
            hitClip(gx, by, 16, 16, top, bottom, (a, b) -> { openMod = mod; scroll = 0; scrollAnim = 0; rebuild(); });
            if (gh) hoverDesc = "Open " + mod.name() + " settings";
        }
    }

    private void drawCardDescription(GuiGraphicsExtractor c, String description, int x, int y, int maxWidth) {
        final float descriptionScale = 1.10f;
        int wrapWidth = Math.max(24, (int) (maxWidth / descriptionScale));
        String first = "", second = "";
        for (String word : description.split("\\s+")) {
            String next = first.isEmpty() ? word : first + " " + word;
            if (tw(next) <= wrapWidth) first = next;
            else second = second.isEmpty() ? word : second + " " + word;
        }
        var matrices = c.pose();
        RenderCompat.push(matrices);
        try {
            RenderCompat.translate(matrices, x, y, 0f);
            RenderCompat.scale(matrices, descriptionScale, descriptionScale, 1f);
            if (!first.isEmpty()) text(c, ellipsize(first, wrapWidth), 0, 0, DIM, false);
            if (!second.isEmpty()) text(c, ellipsize(second, wrapWidth), 0, 9, DIM, false);
        } finally {
            RenderCompat.pop(matrices);
        }
    }

    private void drawModSettings(GuiGraphicsExtractor c, int mx, int my) {
        Mod mod = openMod;
        // back button
        boolean hover = in(mx, my, cx0, cy0, 48, 14);
        float h = an("back", hover ? 1f : 0f, 18f);
        rrBorder(c, cx0, cy0, 48, 14, mix(LINE, accent, h), mix(CARD, CARD_HOVER, h));
        ctext(c, "‹ BACK", cx0 + 24, cy0 + 3, mix(DIM, TXT, h), false);
        hit(cx0, cy0, 48, 14, (a, b) -> { openMod = null; scroll = 0; scrollAnim = 0; rebuild(); });

        text(c, mod.name(), cx0 + 58, cy0 + 3, TXT, true);
        text(c, mod.desc(), cx0 + 58 + Gfx.width(mod.name(), true) + 14, cy0 + 3, DIM, false);

        // master toggle row, then the mod specific settings
        List<Setting> all = new ArrayList<>();
        all.add(toggle("Enable " + mod.name(), mod.key(), mod.def()));
        all.addAll(mod.settings());
        settingsList(c, all, cx0, cy0 + 22, cx1, cy1, mx, my);
    }

    // ------------------------------------------------------------ SETTINGS tab
    private void drawSettingsTab(GuiGraphicsExtractor c, int mx, int my) {
        rrBorder(c, cx0, cy0 + 2, cw, 34, LINE, CARD);
        text(c, "ACCOUNT SWITCHER", cx0 + 10, cy0 + 8, TXT, true);
        text(c, "Choose a saved account for the next launch", cx0 + 10, cy0 + 21, DIM, false);
        text(c, "OPEN  ›", cx1 - 58, cy0 + 14, MergeClientPvP.accent(), true);
        settingsList(c, GENERAL, cx0, cy0 + 46, cx1, cy1, mx, my);
    }

    /** Scrolling list of toggle / slider / color rows. Also registers the click and drag areas. */
    private void settingsList(GuiGraphicsExtractor c, List<Setting> list, int x0, int top, int x1, int bottom, int mx, int my) {
        int rowH = 24, gap = 4;
        int contentH = list.size() * (rowH + gap) - gap;
        maxScroll = Math.max(0, contentH - (bottom - top));
        clampScroll();
        int off = Math.round(scrollAnim);
        c.enableScissor(x0 - 2, top, x1 + 4, bottom);
        for (int i = 0; i < list.size(); i++) {
            Setting s = list.get(i);
            int y = top + i * (rowH + gap) - off;
            if (y + rowH < top || y > bottom) continue;
            boolean hover = in(mx, my, x0, y, x1 - x0, rowH) && my >= top && my < bottom;
            float hv = an("row" + s.key() + s.label(), hover ? 1f : 0f, 16f);
            rrBorder(c, x0, y, x1 - x0, rowH, LINE, mix(CARD, CARD_HOVER, hv));
            int labelSpace = x1 - x0 - (s.type() == T_TOGGLE ? 52 : s.type() == T_COLOR ? 174 : 145);
            text(c, ellipsize(s.label(), labelSpace), x0 + 9, y + 8, TXT, false);
            int right = x1 - 10;
            if (s.type() == T_TOGGLE) drawToggleRow(c, s, x0, y, x1 - x0, rowH, right, top, bottom);
            else if (s.type() == T_SLIDER) drawSliderRow(c, s, x0, y, right, top, bottom);
            else if (s.type() == T_COLOR) drawColorRow(c, s, y, right, mx, my, top, bottom);
            else drawSelectRow(c, s, y, right, top, bottom);
        }
        c.disableScissor();
    }

    private boolean toggleValue(Setting s) { return MergeClientPvP.enabled(s.key(), s.def() == 1); }

    private void drawToggleRow(GuiGraphicsExtractor c, Setting s, int x, int y, int w, int h, int right, int top, int bottom) {
        boolean on = toggleValue(s);
        float v = an("tg" + s.key() + s.label(), on ? 1f : 0f, 16f);
        int sx = right - 28, sy = y + 6;
        rr(c, sx, sy, 28, 12, mix(OFF_BG, accent, v));
        int kx = sx + 2 + Math.round(v * 16);
        rr(c, kx, sy + 2, 8, 8, 0xFFFFFFFF);
        hitClip(x, y, w, h, top, bottom, (a, b) -> MergeClientPvP.setEnabled(s.key(), !toggleValue(s)));
    }

    private int sliderValue(Setting s) { return Math.max(s.min(), Math.min(s.max(), MergeClientPvP.number(s.key(), s.def()))); }

    private String sliderComponent(Setting s, int v) {
        if (s.zeroLabel() != null && v == s.min() && s.min() == 0) return s.zeroLabel();
        if (s.div() > 1) return String.format(Locale.ROOT, "%.1f%s", v / (double) s.div(), s.suffix());
        return v + s.suffix();
    }

    private void drawSliderRow(GuiGraphicsExtractor c, Setting s, int x0, int y, int right, int top, int bottom) {
        int v = sliderValue(s);
        int valueW = 48;
        String vt = sliderComponent(s, v);
        text(c, vt, right - tw(vt), y + 8, accent, false);
        int trackW = Math.min(110, Math.max(48, right - x0 - 124));
        int tx = right - valueW - 8 - trackW, ty = y + 10;
        float frac = (v - s.min()) / (float) Math.max(1, s.max() - s.min());
        float shown = an("sl" + s.key(), frac, 22f);
        c.fill(tx, ty, tx + trackW, ty + 4, OFF_BG);
        c.fill(tx, ty, tx + Math.round(trackW * shown), ty + 4, accent);
        int kx = tx + Math.round(trackW * shown) - 3;
        rr(c, kx, ty - 3, 6, 10, 0xFFFFFFFF);
        BiConsumer<Double, Double> set = (mxd, myd) -> {
            double f = Math.max(0.0, Math.min(1.0, (mxd - tx) / trackW));
            MergeClientPvP.setNumberQuiet(s.key(), s.min() + (int) Math.round(f * (s.max() - s.min())));
        };
        hitDragClip(tx - 6, y, trackW + 12, 24, top, bottom, set, set);
    }

    private void drawColorRow(GuiGraphicsExtractor c, Setting s, int y, int right, int mx, int my, int top, int bottom) {
        int current = 0xFF000000 | MergeClientPvP.number(s.key(), s.def());
        int[] pal = "ui.accent".equals(s.key()) ? THEME_ACCENTS
                : "hud.keystrokes.pressed_color".equals(s.key()) ? UI_PALETTE
                : "hud.keystrokes.text_color".equals(s.key())
                ? new int[]{0xFF777983, 0xFFA3A5B0, 0xFFD5D0DB, 0xFFFFFFFF, 0xFFFFD84A, 0xFFFF6B3D, 0xFFFF5F6D, 0xFFB36BFF}
                : MergeClientPvP.PALETTE;
        int size = 10, gap = 3;
        int start = right - (pal.length * (size + gap) - gap);
        for (int i = 0; i < pal.length; i++) {
            int sx = start + i * (size + gap), sy = y + 6;
            boolean sel = (pal[i] & 0xFFFFFF) == (current & 0xFFFFFF);
            boolean hover = in(mx, my, sx, sy, size, size);
            float g = an("sw" + s.key() + i, sel ? 1f : hover ? 0.5f : 0f, 18f);
            if (g > 0.02f) rr(c, sx - 2, sy - 2, size + 4, size + 4, mix(LINE, 0xFFFFFFFF, g));
            rr(c, sx, sy, size, size, pal[i]);
            final int chosen = pal[i];
            hitClip(sx - 2, sy - 2, size + 4, size + 4, top, bottom, (a, b) -> MergeClientPvP.setNumber(s.key(), chosen));
        }
    }

    // ------------------------------------------------------------ WAYPOINTS tab
    private void drawWaypointsLegacy(GuiGraphicsExtractor c, int mx, int my) {
        var mc = Minecraft.getInstance();

        // creation strip
        rrBorder(c, cx0, cy0, cw, 26, LINE, CARD);
        fieldBg(c, wpName, cx0 + 6, cy0 + 5, 104, 16);
        fieldBg(c, wpX, cx0 + 118, cy0 + 5, 52, 16);
        fieldBg(c, wpY, cx0 + 176, cy0 + 5, 52, 16);
        fieldBg(c, wpZ, cx0 + 234, cy0 + 5, 52, 16);
        int addW = 70, addX = cx1 - 6 - addW;
        boolean addHover = in(mx, my, addX, cy0 + 5, addW, 16);
        float ah = an("wpadd", addHover ? 1f : 0f, 18f);
        rr(c, addX, cy0 + 5, addW, 16, mix(accent, 0xFFFFFFFF, ah * 0.18f));
        ctext(c, "+ ADD", addX + addW / 2, cy0 + 9, MenuPalette.textOnAccent(accent), false);
        hit(addX, cy0 + 5, addW, 16, (a, b) -> addWaypointFromFields(mc));
        if (cw > 560) text(c, "Empty XYZ = your position", cx0 + 294, cy0 + 9, DIM, false);

        // list
        int top = cy0 + 32, bottom = cy1 - 24;
        List<MergeClientPvP.Waypoint> wps = MergeClientPvP.WAYPOINTS;
        int rowH = 26, gap = 4;
        int contentH = wps.size() * (rowH + gap) - gap;
        maxScroll = Math.max(0, contentH - (bottom - top));
        clampScroll();
        int off = Math.round(scrollAnim);

        c.enableScissor(cx0 - 2, top, cx1 + 4, bottom);
        for (int i = 0; i < wps.size(); i++) {
            int y = top + i * (rowH + gap) - off;
            if (y + rowH < top || y > bottom) continue;
            drawWaypointRow(c, wps.get(i), i, y, rowH, mx, my, top, bottom, mc);
        }
        c.disableScissor();
        if (wps.isEmpty()) {
            ctext(c, "No waypoints yet.", (cx0 + cx1) / 2, top + 36, TXT, false);
            ctext(c, "Name one above and press + ADD to save your position, or type XYZ.", (cx0 + cx1) / 2, top + 50, DIM, false);
        }

        // beam color strip for the selected waypoint
        int sy = cy1 - 20;
        c.fill(cx0, sy - 3, cx1, sy - 2, LINE);
        boolean has = selectedWp >= 0 && selectedWp < wps.size();
        text(c, "COLOR", cx0, sy + 4, DIM, false);
        fieldBg(c, wpHex, cx0 + 90, sy + 0, 70, 16);
        int ax = cx0 + 166, aw = 52;
        boolean hv = has && in(mx, my, ax, sy, aw, 16);
        float h = an("wpapply", hv ? 1f : 0f, 18f);
        rrBorder(c, ax, sy, aw, 16, has ? mix(LINE, accent, h) : LINE, has ? mix(CARD, CARD_HOVER, h) : CARD);
        ctext(c, "APPLY", ax + aw / 2, sy + 4, has ? TXT : DIM, false);
        hit(ax, sy, aw, 16, (a, b) -> applyHex(mc));
        if (has) {
            var wp = wps.get(selectedWp);
            text(c, wp.name(), ax + aw + 12, sy + 4, wp.color(), false);
        } else if (!wps.isEmpty()) {
            text(c, "Select a waypoint to change its color.", ax + aw + 12, sy + 4, DIM, false);
        }
    }

    private void drawWaypointRow(GuiGraphicsExtractor c, MergeClientPvP.Waypoint wp, int index, int y, int h, int mx, int my, int top, int bottom, Minecraft mc) {
        int x = cx0, w = cw;
        boolean sel = index == selectedWp;
        boolean hover = in(mx, my, x, y, w, h) && my >= top && my < bottom;
        float hv = an("wr" + index, hover ? 1f : 0f, 16f);
        rrBorder(c, x, y, w, h, sel ? accent : LINE, mix(CARD, CARD_HOVER, hv));
        hitClip(x, y, w, h, top, bottom, (a, b) -> selectWaypoint(index));

        // icon
        int color = wp.visible() ? wp.color() : OFF_BG;
        rr(c, x + 6, y + 6, 16, 16, color);
        String icon = wp.death() ? "☠" : (wp.name().isEmpty() ? "W" : String.valueOf(Character.toUpperCase(wp.name().charAt(0))));
        ctext(c, icon, x + 14, y + 10, DARK, false);

        // name + info
        String dist;
        if (mc.player == null || mc.level == null) dist = "";
        else if (!wp.dimension().equals(mc.level.dimension().identifier().toString())) dist = "other dimension";
        else dist = String.format(Locale.ROOT, "%.1fm", wp.distanceTo(mc.player));
        int detailWidth = Math.max(0, cw - (cw > 400 ? 170 : 82));
        text(c, ellipsize(wp.name(), detailWidth), x + 29, y + 6, wp.visible() ? TXT : DIM, false);
        String coordinates = (int) Math.floor(wp.x()) + ", " + (int) Math.floor(wp.y()) + ", "
                + (int) Math.floor(wp.z()) + "   " + dist;
        text(c, ellipsize(coordinates, detailWidth), x + 29, y + 16, DIM, false);

        // right side: trash, eye, swatches
        int tx = x + w - 20;
        boolean th = in(mx, my, tx, y + 7, 14, 14) && hover;
        float t = an("wt" + index, th ? 1f : 0f, 18f);
        rr(c, tx, y + 7, 14, 14, mix(OFF_BG, DANGER, t * 0.9f));
        ctext(c, "×", tx + 7, y + 10, mix(DIM, TXT, t), false);
        hitClip(tx, y + 7, 14, 14, top, bottom, (a, b) -> {
            MergeClientPvP.removeWaypoint(index);
            if (selectedWp == index) {
                selectedWp = -1;
                if (wpName != null) wpName.setValue("");
                if (wpX != null) wpX.setValue("");
                if (wpY != null) wpY.setValue("");
                if (wpZ != null) wpZ.setValue("");
            } else if (selectedWp > index) selectedWp--;
            rebuild();
            if (selectedWp >= 0) selectWaypoint(selectedWp);
        });

        int ex = tx - 18;
        boolean eh = in(mx, my, ex, y + 7, 14, 14) && hover;
        float ev = an("we" + index, eh ? 1f : 0f, 18f);
        rr(c, ex, y + 7, 14, 14, mix(wp.visible() ? alpha(accent, 255) : OFF_BG, 0xFFFFFFFF, ev * 0.15f));
        ctext(c, wp.visible() ? "●" : "○", ex + 7, y + 10, wp.visible() ? DARK : DIM, false);
        hitClip(ex, y + 7, 14, 14, top, bottom, (a, b) -> MergeClientPvP.setWaypointVisible(index, !wp.visible()));

        int size = 9, sg = 3, n = 8;
        int sx0 = ex - 10 - (n * (size + sg) - sg);
        if (cw > 400) {
            for (int i = 0; i < n; i++) {
                int sx = sx0 + i * (size + sg), sy = y + 9;
                boolean cur = (MergeClientPvP.PALETTE[i] & 0xFFFFFF) == (wp.color() & 0xFFFFFF);
                if (cur) rr(c, sx - 2, sy - 2, size + 4, size + 4, 0xFFFFFFFF);
                rr(c, sx, sy, size, size, MergeClientPvP.PALETTE[i]);
                final int chosen = MergeClientPvP.PALETTE[i];
                hitClip(sx - 2, sy - 2, size + 4, size + 4, top, bottom, (a, b) -> {
                    MergeClientPvP.setWaypointColor(index, chosen);
                    if (selectedWp != index) selectWaypoint(index);
                    if (wpHex != null)
                        wpHex.setValue(String.format("#%06X", chosen & 0xFFFFFF));
                });
            }
        }
    }

    private void selectWaypoint(int index) {
        selectedWp = index;
        if (index >= 0 && index < MergeClientPvP.WAYPOINTS.size()) {
            MergeClientPvP.Waypoint waypoint = MergeClientPvP.WAYPOINTS.get(index);
            if (wpName != null) wpName.setValue(waypoint.name());
            if (wpX != null) wpX.setValue(Double.toString(waypoint.x()));
            if (wpY != null) wpY.setValue(Double.toString(waypoint.y()));
            if (wpZ != null) wpZ.setValue(Double.toString(waypoint.z()));
            if (wpHex != null) wpHex.setValue(String.format("#%06X", waypoint.color() & 0xFFFFFF));
        }
    }

    private void saveWaypointFromFields(Minecraft mc) {
        if (selectedWp < 0 || selectedWp >= MergeClientPvP.WAYPOINTS.size()) return;
        MergeClientPvP.Waypoint waypoint = MergeClientPvP.WAYPOINTS.get(selectedWp);
        try {
            String name = wpName.getValue().isBlank() ? waypoint.name() : wpName.getValue().trim();
            double x = wpX.getValue().isBlank() ? waypoint.x() : Double.parseDouble(wpX.getValue());
            double y = wpY.getValue().isBlank() ? waypoint.y() : Double.parseDouble(wpY.getValue());
            double z = wpZ.getValue().isBlank() ? waypoint.z() : Double.parseDouble(wpZ.getValue());
            MergeClientPvP.updateWaypoint(selectedWp, name, x, y, z);
            selectWaypoint(selectedWp);
        } catch (NumberFormatException ex) {
            if (mc.player != null)
                mc.player.sendOverlayMessage(Component.literal("Enter valid X, Y and Z numbers."));
        }
    }

    private void applyHex(Minecraft mc) {
        if (selectedWp < 0 || selectedWp >= MergeClientPvP.WAYPOINTS.size() || wpHex == null) return;
        String hex = wpHex.getValue().replace("#", "");
        if (hex.length() != 6) { if (mc.player != null) mc.player.sendOverlayMessage(Component.literal("Use a six-digit hex color, e.g. #39A9FF.")); return; }
        try { MergeClientPvP.setWaypointColor(selectedWp, (int) Long.parseLong(hex, 16)); }
        catch (NumberFormatException ignored) { }
    }

    private void addWaypointFromFields(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        try {
            double x = wpX.getValue().isBlank() ? mc.player.getX() : Double.parseDouble(wpX.getValue());
            double y = wpY.getValue().isBlank() ? mc.player.getY() : Double.parseDouble(wpY.getValue());
            double z = wpZ.getValue().isBlank() ? mc.player.getZ() : Double.parseDouble(wpZ.getValue());
            String name = wpName.getValue().isBlank() ? "Waypoint " + (MergeClientPvP.WAYPOINTS.size() + 1) : wpName.getValue().trim();
            MergeClientPvP.addWaypoint(name, x, y, z, mc);
            selectedWp = MergeClientPvP.WAYPOINTS.size() - 1;
            scroll = 1 << 20;
            rebuild();
            selectWaypoint(selectedWp);
        } catch (NumberFormatException ex) {
            mc.player.sendOverlayMessage(Component.literal("Enter valid X, Y and Z numbers (or leave them empty)."));
        }
    }

    /**
     * Toggle hit-test fallback. The custom hit list is rebuilt by the render pass; this keeps
     * switches responsive on the first frame after opening, after resize, and on 26.3 input events.
     */
    private boolean handleDirectToggleClick(double mx, double my) {
        if (tab == Tab.MODS && openMod == null) {
            int chipRows = 1, chipX = cx0;
            for (String name : CATS) {
                int chipW = Math.min(tw(name) + 14, cw);
                if (chipX > cx0 && chipX + chipW > cx1) { chipX = cx0; chipRows++; }
                chipX += chipW + 4;
            }
            int top = cy0 + chipRows * 18 + 2, bottom = cy1;
            List<Mod> list = filtered();
            int gap = 8;
            int cols = 2;
            int cardW = (cw - gap * (cols - 1)) / cols, cardH = 68;
            int off = Math.round(scrollAnim);
            for (int i = 0; i < list.size(); i++) {
                int col = i % cols, row = i / cols;
                int x = cx0 + col * (cardW + gap);
                int y = top + row * (cardH + gap) - off;
                int sx = x + cardW - 50, sy = y + cardH - 21 + 2;
                Mod mod = list.get(i);
                if (y + cardH < top || y > bottom || my < top || my >= bottom) continue;
                if (!in((int) mx, (int) my, x, y, cardW, cardH)) continue;
                // Match the drawn card behavior directly: the gear opens settings; any other
                // click on the card toggles the module. This does not depend on cached render hits.
                int gearX = sx - 20, gearY = y + cardH - 21;
                if (!mod.settings().isEmpty() && in((int) mx, (int) my, gearX, gearY, 16, 16)) {
                    openMod = mod;
                    scroll = 0;
                    scrollAnim = 0;
                    rebuild();
                    return true;
                }
                MergeClientPvP.setEnabled(mod.key(), !MergeClientPvP.enabled(mod.key(), mod.def()));
                return true;
            }
        }
        if (tab == Tab.MODS && openMod != null) {
            List<Setting> list = new ArrayList<>();
            list.add(toggle("Enable " + openMod.name(), openMod.key(), openMod.def()));
            list.addAll(openMod.settings());
            return handleSettingToggleAt(list, cx0, cy0 + 22, cx1, cy1, mx, my);
        }
        if (tab == Tab.SETTINGS) {
            if (in((int) mx, (int) my, cx0, cy0 + 2, cw, 34)) {
                Minecraft.getInstance().gui.setScreen(new AccountSwitcherScreen());
                return true;
            }
            return handleSettingToggleAt(GENERAL, cx0, cy0 + 46, cx1, cy1, mx, my);
        }
        return false;
    }

    private boolean handleSettingToggleAt(List<Setting> list, int x0, int top, int x1, int bottom, double mx, double my) {
        int rowH = 24, gap = 4, off = Math.round(scrollAnim);
        if (my < top || my >= bottom) return false;
        for (int i = 0; i < list.size(); i++) {
            Setting setting = list.get(i);
            if (setting.type() != T_TOGGLE) continue;
            int y = top + i * (rowH + gap) - off;
            if (in((int) mx, (int) my, x0, y, x1 - x0, rowH)) {
                MergeClientPvP.setEnabled(setting.key(), !toggleValue(setting));
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) return true;
        double mx = toUiX(event.x()), my = toUiY(event.y());
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && handleDirectToggleClick(mx, my)) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.button() == -1 || h.button() == button) {
                if (mx >= h.x() && mx < h.x() + h.w() && my >= h.y() && my < h.y() + h.h()) {
                    h.click().accept(mx, my);
                    if (h.drag() != null) {
                        activeDrag = h;
                        setDragging(true);
                    }
                    return true;
                }
            }
        }
        setFocused(null);
        return super.mouseClicked(new MouseButtonEvent(mx, my, event.buttonInfo()), doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mx = toUiX(event.x()), my = toUiY(event.y());
        dx /= menuScale();
        dy /= menuScale();
        if (activeDrag != null && activeDrag.drag() != null) { activeDrag.drag().accept(mx, my); return true; }
        return super.mouseDragged(new MouseButtonEvent(mx, my, event.buttonInfo()), dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean consumed = super.mouseReleased(
                new MouseButtonEvent(toUiX(event.x()), toUiY(event.y()), event.buttonInfo()));
        if (activeDrag != null) {
            activeDrag = null;
            setDragging(false);
            MergeClientPvP.saveConfig();
            return true;
        }
        setDragging(false);
        return consumed;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        mx = toUiX(mx);
        my = toUiY(my);
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(vertical * 22)));
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
