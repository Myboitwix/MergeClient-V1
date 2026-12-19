package com.mergeclient.pvp;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public final class PvPHud {
    private PvPHud() {}
    private static final int WHITE = 0xFFF3F7FF;
    private static boolean disabledForSession;
    private static boolean failureReported;
    private static final Map<String, Float> KEY_ANIMATIONS = new HashMap<>();
    private static long keyAnimationNanos;

    /** Last-resort protection: disable only MergeClient's HUD if a render callback fails. */
    public static void disableForSession(Throwable error) {
        disabledForSession = true;
        if (failureReported) return;
        failureReported = true;
        System.err.println("[MergeClient PvP] HUD disabled for this session after a rendering error; vanilla gameplay will continue.");
        error.printStackTrace(System.err);
    }

    /** One movable HUD element. Width and height are measured before the HUD scale is applied. */
    record Element(String id, int x, int y, int w, int h, String line, List<Effect> effects, List<ArmorPiece> armor) {}
    private record Effect(RegistryEntry<StatusEffect> type, int amplifier, int ticks, boolean infinite) {}
    private record ArmorPiece(net.minecraft.item.ItemStack stack, int durability) {}

    private static final int TILE = 26, TILE_GAP = 2, COLUMNS = 4;

    public static int hudScale() { return Math.max(25, Math.min(230, MergeClientPvP.number("hud.scale", 75))); }
    static int keystrokesScalePercent() { return Math.max(25, Math.min(200, MergeClientPvP.number("hud.keystrokes.scale", 100))); }
    private static float elementScale(String id) {
        return HudScale.forElement(id, hudScale(), keystrokesScalePercent());
    }
    static int scalePercent(String id) { return Math.round(elementScale(id) * 100.0f); }
    static int renderedWidth(Element e) { return HudScale.dimension(e.w(), elementScale(e.id())); }
    static int renderedHeight(Element e) { return HudScale.dimension(e.h(), elementScale(e.id())); }

    public static void render(MinecraftClient mc, DrawContext draw) {
        if (disabledForSession || mc.player == null || mc.world == null || mc.options.hudHidden) return;
        if (mc.currentScreen instanceof HudEditorScreen) return;
        PlayerEntity p = mc.player;
        for (Element e : layout(mc, false)) drawElement(mc, draw, e);

        if (MergeClientPvP.enabled("waypoints.enabled", true)) renderWaypoints(mc, draw);

        if (MergeClientPvP.enabled("visual.hit_color", false) && p.age - MergeClientPvP.lastHitAge() >= 0
                && p.age - MergeClientPvP.lastHitAge() <= 5) {
            int flash = (0x99 << 24) | (MergeClientPvP.number("visual.hit_color_value", 0xFFFF4F72) & 0xFFFFFF);
            int inset = 3, sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
            draw.fill(0, 0, sw, inset, flash);
            draw.fill(0, sh - inset, sw, sh, flash);
            draw.fill(0, 0, inset, sh, flash);
            draw.fill(sw - inset, 0, sw, sh, flash);
        }
        if (MergeClientPvP.enabled("hud.custom_crosshair", false)) {
            int cx = mc.getWindow().getScaledWidth() / 2, cy = mc.getWindow().getScaledHeight() / 2;
            int gap = MergeClientPvP.number("crosshair.gap", 4), len = MergeClientPvP.number("crosshair.length", 5), thick = MergeClientPvP.number("crosshair.thickness", 1);
            int color = MergeClientPvP.number("crosshair.color", 0xFF62B8FF);
            draw.fill(cx - len - gap, cy - thick / 2, cx - gap, cy + (thick + 1) / 2, color);
            draw.fill(cx + gap, cy - thick / 2, cx + gap + len, cy + (thick + 1) / 2, color);
            draw.fill(cx - thick / 2, cy - len - gap, cx + (thick + 1) / 2, cy - gap, color);
            draw.fill(cx - thick / 2, cy + gap, cx + (thick + 1) / 2, cy + gap + len, color);
        }
    }

    // ------------------------------------------------------------------ HUD elements
    /** Builds the enabled HUD elements. In sample mode (HUD editor) empty elements show placeholder content. */
    static List<Element> layout(MinecraftClient mc, boolean sample) {
        List<Element> out = new ArrayList<>();
        PlayerEntity p = mc.player;
        if (p == null) return out;
        if (MergeClientPvP.enabled("hud.fps", true)) line(mc, out, "fps", "FPS  " + mc.getCurrentFps());
        if (MergeClientPvP.enabled("hud.ping", true)) {
            var entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
            line(mc, out, "ping", "PING  " + (entry == null ? "-" : entry.getLatency() + " ms"));
        }
        if (MergeClientPvP.enabled("hud.coords", true)) line(mc, out, "coords", String.format("XYZ  %d / %d / %d", p.getBlockX(), p.getBlockY(), p.getBlockZ()));
        if (MergeClientPvP.enabled("hud.direction", true)) line(mc, out, "direction", "FACING  " + p.getHorizontalFacing().asString().toUpperCase());
        if (MergeClientPvP.enabled("hud.health", false))
            line(mc, out, "health", sample ? "HEALTH  20.0 / 20.0" : String.format("HEALTH  %.1f / %.1f", p.getHealth(), p.getMaxHealth()));
        if (MergeClientPvP.enabled("hud.hunger", false))
            line(mc, out, "hunger", sample ? "FOOD  20 / 20" : "FOOD  " + p.getHungerManager().getFoodLevel() + " / 20");
        if (MergeClientPvP.enabled("hud.held_item", false)) {
            ItemStack held = p.getMainHandStack();
            String heldName = held.isEmpty() ? (sample ? "Diamond Sword" : "Empty") : held.getName().getString();
            int heldCount = held.isEmpty() && sample ? 1 : held.getCount();
            line(mc, out, "held_item", "HELD  " + heldName + " x" + heldCount);
        }
        if (MergeClientPvP.enabled("hud.keystrokes", true)) {
            boolean showMouse = MergeClientPvP.enabled("hud.keystrokes.mouse", true);
            int w = showMouse ? 148 : 72, h = 68;
            float scale = elementScale("keys");
            int x = MergeClientPvP.enabled("hud.right", false) ? mc.getWindow().getScaledWidth() - HudScale.dimension(w, scale) - 4 : 4;
            x = fitX(mc, MergeClientPvP.number("hud.pos.keys.x", x), w, scale);
            int y = MergeClientPvP.number("hud.pos.keys.y", defaultStackY(out));
            y = fitY(mc, y, h, scale);
            out.add(new Element("keys", x, y, w, h, null, null, null));
        }
        if (MergeClientPvP.enabled("hud.cps", true)) line(mc, out, "cps", "CPS  L " + MergeClientPvP.cps(0) + "  R " + MergeClientPvP.cps(1));
        if (MergeClientPvP.enabled("hud.clock", false))
            line(mc, out, "clock", "TIME  " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        if (MergeClientPvP.enabled("hud.memory", false)) {
            long used = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024);
            long max = Runtime.getRuntime().maxMemory() / (1024 * 1024);
            line(mc, out, "memory", "MEM  " + used + " / " + max + " MB");
        }
        if (MergeClientPvP.enabled("hud.session", false))
            line(mc, out, "session", "SESSION  " + MergeClientPvP.sessionElapsed());
        if (MergeClientPvP.enabled("hud.world_time", false)) {
            long ticks = mc.world.getTime() % 24000L;
            int hour = (int) ((ticks + 6000L) % 24000L / 1000L);
            int minute = (int) ((ticks % 1000L) * 60L / 1000L);
            line(mc, out, "world_time", String.format("WORLD  %02d:%02d", hour, minute));
        }
        if (MergeClientPvP.enabled("hud.armor", true)) {
            List<ArmorPiece> pieces = new ArrayList<>(4);
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (EquipmentSlot slot : slots) {
                var stack = p.getEquippedStack(slot);
                if (!stack.isEmpty()) {
                    int durability = stack.isDamageable()
                            ? Math.max(0, 100 - (int) (100.0 * stack.getDamage() / stack.getMaxDamage()))
                            : -1;
                    pieces.add(new ArmorPiece(stack, durability));
                }
            }
            if (pieces.isEmpty() && sample) {
                ItemStack[] preview = {new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE),
                        new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS)};
                for (ItemStack stack : preview) pieces.add(new ArmorPiece(stack, 100));
            }
            if (!pieces.isEmpty()) {
                boolean vertical = "vertical".equals(MergeClientPvP.OPTIONS.getProperty("hud.armor.layout", "horizontal"));
                int w = vertical ? 56 : 176, h = vertical ? pieces.size() * 20 : 18;
                int x = MergeClientPvP.enabled("hud.right", false) ? mc.getWindow().getScaledWidth() - w * hudScale() - 4 : 4;
                x = fitX(mc, MergeClientPvP.number("hud.pos.armor.x", x), w);
                int y = MergeClientPvP.number("hud.pos.armor.y", defaultStackY(out));
                y = fitY(mc, y, h);
                out.add(new Element("armor", x, y, w, h, null, null, pieces));
            }
        }
        if (MergeClientPvP.enabled("hud.combo", true) && (sample || MergeClientPvP.combo() > 0)) line(mc, out, "combo", "COMBO  " + MergeClientPvP.combo());
        if (MergeClientPvP.enabled("hud.reach", false)) {
            if (mc.crosshairTarget instanceof EntityHitResult hit) line(mc, out, "reach", String.format("TARGET DIST  %.2f m", p.distanceTo(hit.getEntity())));
            else if (sample) line(mc, out, "reach", "TARGET DIST  3.00 m");
        }
        if (MergeClientPvP.enabled("hud.target_info", false)) {
            if (mc.crosshairTarget instanceof EntityHitResult hit) {
                var target = hit.getEntity();
                String info = "TARGET  " + target.getName().getString();
                if (target instanceof LivingEntity living)
                    info += String.format("  %.1f / %.1f HP", living.getHealth(), living.getMaxHealth());
                line(mc, out, "target_info", info);
            } else if (sample) {
                line(mc, out, "target_info", "TARGET  (aim at an entity)");
            }
        }
        if (MergeClientPvP.enabled("hud.potions", true)) {
            List<Effect> effects = new ArrayList<>();
            for (StatusEffectInstance i : p.getStatusEffects()) effects.add(new Effect(i.getEffectType(), i.getAmplifier(), i.getDuration(), i.isInfinite()));
            effects.sort(Comparator.comparing((Effect e) -> e.type().value().getTranslationKey()));
            if (effects.isEmpty() && sample) {
                effects.add(new Effect(StatusEffects.SPEED, 1, 1240, false));
                effects.add(new Effect(StatusEffects.STRENGTH, 0, 9600, false));
                effects.add(new Effect(StatusEffects.FIRE_RESISTANCE, 0, 160, false));
            }
            if (!effects.isEmpty()) {
                int cols = Math.min(COLUMNS, effects.size()), rows = (effects.size() + COLUMNS - 1) / COLUMNS;
                int w = cols * (TILE + TILE_GAP) - TILE_GAP, h = rows * (TILE + TILE_GAP) - TILE_GAP;
                int x = fitX(mc, MergeClientPvP.number("hud.pos.potions.x", mc.getWindow().getScaledWidth() - w * hudScale() - 4), w);
                int y = MergeClientPvP.number("hud.pos.potions.y", 4);
                y = fitY(mc, y, h);
                out.add(new Element("potions", x, y, w, h, null, effects, null));
            }
        }
        return out;
    }

    /** Adds a text element. Positions are stored per module, so enabling one mod never moves another. */
    private static void line(MinecraftClient mc, List<Element> out, String id, String text) {
        int w = mc.textRenderer.getWidth(text) + 6, h = 12;
        int x = MergeClientPvP.enabled("hud.right", false) ? mc.getWindow().getScaledWidth() - w * hudScale() - 4 : 4;
        x = fitX(mc, MergeClientPvP.number("hud.pos." + id + ".x", x), w);
        int y = MergeClientPvP.number("hud.pos." + id + ".y", defaultStackY(out));
        y = fitY(mc, y, h);
        out.add(new Element(id, x, y, w, h, text, null, null));
    }

    private static int defaultStackY(List<Element> elements) {
        int total = elements.stream().mapToInt(element -> Math.max(22, renderedHeight(element) + 8)).sum();
        return (MergeClientPvP.enabled("hud.right", false) ? 66 : 4) + total;
    }

    private static int fitX(MinecraftClient mc, int x, int w) {
        return fitX(mc, x, w, hudScale());
    }

    private static int fitX(MinecraftClient mc, int x, int w, float scale) {
        return Math.max(0, Math.min(Math.max(0, mc.getWindow().getScaledWidth() - HudScale.dimension(w, scale)), x));
    }

    private static int fitY(MinecraftClient mc, int y, int h) {
        return fitY(mc, y, h, hudScale());
    }

    private static int fitY(MinecraftClient mc, int y, int h, float scale) {
        return Math.max(0, Math.min(Math.max(0, mc.getWindow().getScaledHeight() - HudScale.dimension(h, scale)), y));
    }

    static void drawElement(MinecraftClient mc, DrawContext draw, Element e) {
        var m = draw.getMatrices();
        RenderCompat.push(m);
        try {
            RenderCompat.translate(m, (float) e.x(), (float) e.y(), 0f);
            float scale = elementScale(e.id());
            RenderCompat.scale(m, scale, scale, 1f);
            if (e.line() != null) {
                if (MergeClientPvP.enabled("hud.background", false)) draw.fill(0, 0, e.w(), e.h(), 0x80000000);
                draw.drawText(mc.textRenderer, Text.literal(e.line()), 3, 2, WHITE, true);
            } else if ("keys".equals(e.id())) {
                drawKeystrokes(mc, draw);
            } else if ("armor".equals(e.id())) {
                for (int i = 0; i < e.armor().size(); i++) {
                    ArmorPiece piece = e.armor().get(i);
                    boolean vertical = "vertical".equals(MergeClientPvP.OPTIONS.getProperty("hud.armor.layout", "horizontal"));
                    int x = vertical ? 0 : i * 44;
                    int y = vertical ? i * 20 : 0;
                    draw.drawItem(piece.stack(), x, y);
                    if (piece.durability() < 0) continue;
                    String value = piece.durability() + "%";
                    int color = piece.durability() >= 0 && piece.durability() <= 20 ? 0xFFFF6262
                            : piece.durability() >= 0 && piece.durability() <= 50 ? 0xFFFFD45C : WHITE;
                    Gfx.text(draw, value, x + 18, y + 5, color, true);
                }
            } else {
                for (int i = 0; i < e.effects().size(); i++)
                    drawEffect(mc, draw, e.effects().get(i), (i % COLUMNS) * (TILE + TILE_GAP), (i / COLUMNS) * (TILE + TILE_GAP));
            }
        } finally {
            RenderCompat.pop(m);
        }
    }

    /** Clean, compact key display with a dedicated mouse column and smooth press feedback. */
    private static void drawKeystrokes(MinecraftClient mc, DrawContext draw) {
        int accent = MergeClientPvP.number("hud.keystrokes.pressed_color", MergeClientPvP.DEFAULT_ACCENT);
        var options = mc.options;
        long now = System.nanoTime();
        float delta = keyAnimationNanos == 0 ? 0.016f : Math.min(0.05f, (now - keyAnimationNanos) / 1.0e9f);
        keyAnimationNanos = now;
        boolean showMouse = MergeClientPvP.enabled("hud.keystrokes.mouse", true);
        int width = showMouse ? 148 : 72;
        int opacity = Math.max(0, Math.min(100, MergeClientPvP.number("hud.keystrokes.opacity", 0)));
        drawKey(mc, draw, "forward", options.forwardKey, 26, 3, 20, accent, delta, opacity);
        drawKey(mc, draw, "left", options.leftKey, 3, 25, 20, accent, delta, opacity);
        drawKey(mc, draw, "back", options.backKey, 26, 25, 20, accent, delta, opacity);
        drawKey(mc, draw, "right", options.rightKey, 49, 25, 20, accent, delta, opacity);
        drawSpaceKey(draw, options.jumpKey, accent, delta, opacity);
        if (showMouse) {
            boolean showCps = MergeClientPvP.enabled("hud.keystrokes.cps", true);
            drawMouseButton(draw, "mouse-left", "LMB", 0, options.attackKey.isPressed(), accent, delta, opacity, showCps);
            drawMouseButton(draw, "mouse-right", "RMB", 1, options.useKey.isPressed(), accent, delta, opacity, showCps);
        }
    }

    private static void drawKey(MinecraftClient mc, DrawContext draw, String id,
                                net.minecraft.client.option.KeyBinding binding,
                                int x, int y, int size, int accent, float delta, int opacity) {
        float press = keyProgress(id, binding.isPressed(), delta);
        int border = blend(0xFF45404D, accent, press);
        int fill = withOpacity(blend(0xFF111016, 0xFF38264B, press), opacity);
        Gfx.round(draw, x, y, size, size, 4, border);
        Gfx.round(draw, x + 1, y + 1, size - 2, size - 2, 3, fill);
        String label = binding.getBoundKeyLocalizedText().getString().toUpperCase(java.util.Locale.ROOT);
        if (label.codePointCount(0, label.length()) > 3)
            label = label.substring(0, label.offsetByCodePoints(0, 3));
        int textColor = MergeClientPvP.number("hud.keystrokes.text_color", 0xFFE9E5EF);
        Gfx.centered(draw, label, x + size / 2f, y + 6, blend(textColor, 0xFFFFFFFF, press), true);
    }

    private static void drawSpaceKey(DrawContext draw,
                                     net.minecraft.client.option.KeyBinding binding, int accent, float delta, int opacity) {
        float press = keyProgress("jump", binding.isPressed(), delta);
        Gfx.round(draw, 3, 48, 66, 17, 4, blend(0xFF45404D, accent, press));
        Gfx.round(draw, 4, 49, 64, 15, 3, withOpacity(blend(0xFF111016, 0xFF38264B, press), opacity));
        Gfx.centered(draw, "SPACE", 36, 52,
                blend(MergeClientPvP.number("hud.keystrokes.text_color", 0xFFE9E5EF), 0xFFFFFFFF, press), true);
    }

    private static void drawMouseButton(DrawContext draw, String id, String label, int button,
                                        boolean pressed, int accent, float delta, int opacity, boolean showCps) {
        float progress = keyProgress(id, pressed, delta);
        int x = 79, y = button == 0 ? 7 : 37;
        Gfx.round(draw, x, y, 64, 24, 4, blend(0xFF45404D, accent, progress));
        Gfx.round(draw, x + 1, y + 1, 62, 22, 3,
                withOpacity(blend(0xFF111016, 0xFF38264B, progress), opacity));
        Gfx.text(draw, label, x + 7, y + 8, blend(0xFFC6C0CE, 0xFFFFFFFF, progress), true);
        if (showCps) {
            String cps = MergeClientPvP.cps(button) + " CPS";
            Gfx.text(draw, cps, x + 31, y + 8,
                    MergeClientPvP.number("hud.keystrokes.text_color", 0xFFE9E5EF), true);
        }
    }

    private static int withOpacity(int color, int opacity) {
        return (Math.max(0, Math.min(100, opacity)) * (color >>> 24) / 100 << 24) | (color & 0xFFFFFF);
    }

    private static float keyProgress(String id, boolean pressed, float dt) {
        float target = pressed ? 1f : 0f;
        float value = KEY_ANIMATIONS.getOrDefault(id, target);
        value += (target - value) * (1f - (float) Math.exp(-22f * dt));
        KEY_ANIMATIONS.put(id, value);
        return value;
    }

    private static int blend(int from, int to, float amount) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            result |= (a + Math.round((b - a) * amount)) << shift;
        }
        return result;
    }

    /** Beveled slot with the effect icon, level in the top right and time left in the bottom left. */
    private static void drawEffect(MinecraftClient mc, DrawContext draw, Effect e, int x, int y) {
        draw.fill(x + 1, y, x + TILE - 1, y + TILE, 0xFF0C0E10);
        draw.fill(x, y + 1, x + TILE, y + TILE - 1, 0xFF0C0E10);
        draw.fill(x + 1, y + 1, x + TILE - 1, y + TILE - 1, 0xFF6A7076);
        draw.fill(x + 2, y + 2, x + TILE - 2, y + TILE - 2, 0xE61B1F22);
        draw.fill(x + 2, y + TILE - 3, x + TILE - 2, y + TILE - 2, 0xFF33383D);
        var sprite = mc.getStatusEffectSpriteManager().getSprite(e.type());
        RenderCompat.drawSprite(draw, sprite, x + 4, y + 3, 18, 18);
        var m = draw.getMatrices();
        RenderCompat.push(m);
        try {
            // Newer GUI matrix stacks are 2D; sequential draw order keeps labels above the icon.
            if (e.amplifier() > 0) {
                String level = roman(e.amplifier() + 1);
                draw.drawText(mc.textRenderer, level, x + TILE - 2 - mc.textRenderer.getWidth(level), y + 2, WHITE, true);
            }
            String time = e.infinite() ? "\u221e" : e.ticks() >= 72000 ? (e.ticks() / 72000) + "h"
                    : e.ticks() >= 12000 ? (e.ticks() / 1200) + "m" : formatTime(e.ticks());
            int color = !e.infinite() && e.ticks() <= 200 ? 0xFFFF5555 : WHITE;
            draw.drawText(mc.textRenderer, time, x + 2, y + TILE - 9, color, true);
        } finally {
            RenderCompat.pop(m);
        }
    }

    private static String roman(int n) {
        String[] r = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 1 && n <= r.length ? r[n - 1] : Integer.toString(n);
    }

    // ------------------------------------------------------------------ waypoints in the world
    private static void renderWaypoints(MinecraftClient mc, DrawContext draw) {
        Camera cam = mc.gameRenderer.getCamera();
        if (cam == null) return;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        float fov = MergeClientPvP.worldFov();
        String dimension = mc.world.getRegistryKey().getValue().toString();
        boolean beams = MergeClientPvP.enabled("waypoints.beam", false);
        int maxDistance = MergeClientPvP.number("waypoint.max_distance", 0);
        double beamHeight = MergeClientPvP.number("waypoint.beam_height", 256);
        Vec3d camPos = cam.getPos();

        for (MergeClientPvP.Waypoint wp : MergeClientPvP.WAYPOINTS) {
            if (!wp.visible() || !wp.dimension().equals(dimension)) continue;
            double cx = Math.floor(wp.x()) + 0.5, cz = Math.floor(wp.z()) + 0.5; // block center
            double dx = cx - camPos.x, dy = wp.y() - camPos.y, dz = cz - camPos.z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (maxDistance > 0 && distance > maxDistance) continue;
            if (beams) drawBeam(draw, cam, cx, wp.y(), cz, beamHeight, wp.color(), sw, sh, fov);
            double[] label = project(cam, cx, wp.y() + 1.6, cz, sw, sh, fov);
            if (label != null && label[0] > -40 && label[0] < sw + 40 && label[1] > 0 && label[1] < sh + 20 && distance > 1.5)
                drawLabel(mc, draw, wp, (int) Math.round(label[0]), (int) Math.round(label[1]), distance);
        }
    }

    /** Colored square with the initial (a skull for deaths), then the name and the distance in meters. */
    private static void drawLabel(MinecraftClient mc, DrawContext draw, MergeClientPvP.Waypoint wp, int sx, int sy, double distance) {
        var font = mc.textRenderer;
        String name = wp.name().isEmpty() ? "Waypoint" : wp.name();
        String dist = String.format("%.1fm", distance);
        if (wp.death()) {
            drawSkull(draw, sx - 9, sy - 40);
        } else {
            int color = 0xC8000000 | (wp.color() & 0xFFFFFF);
            draw.fill(sx - 9, sy - 41, sx + 9, sy - 20, color);
            String initial = name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase();
            var m = draw.getMatrices();
            RenderCompat.push(m);
            try {
                RenderCompat.translate(m, sx - (font.getWidth(initial) - 1) * 0.75f, sy - 36f, 0f);
                RenderCompat.scale(m, 1.5f, 1.5f, 1f);
                draw.drawText(font, initial, 0, 0, WHITE, true);
            } finally {
                RenderCompat.pop(m);
            }
        }
        tag(mc, draw, name, sx, sy - 18);
        tag(mc, draw, dist, sx, sy - 8);
    }

    private static void tag(MinecraftClient mc, DrawContext draw, String s, int sx, int y) {
        int w = mc.textRenderer.getWidth(s);
        draw.fill(sx - w / 2 - 2, y - 1, sx - w / 2 + w + 1, y + 9, 0x59000000);
        draw.drawText(mc.textRenderer, s, sx - w / 2, y, WHITE, true);
    }

    private static final String[] SKULL = {
            ".#######.", "#########", "#########", "#..###..#", "#..###..#", "####.####", ".#######.", "..#.#.#..", "..#.#.#.."};

    private static void drawSkull(DrawContext draw, int x, int y) {
        for (int row = 0; row < SKULL.length; row++)
            for (int col = 0; col < SKULL[row].length(); col++)
                if (SKULL[row].charAt(col) == '#') draw.fill(x + col * 2, y + row * 2, x + col * 2 + 2, y + row * 2 + 2, WHITE);
    }

    /**
     * Thin vertical beam rising from the waypoint. It is built in screen space from the real 3D line, so it stays
     * thin at any distance and is visible from far away. Near-plane clipping handles beams you are standing next to.
     */
    private static void drawBeam(DrawContext draw, Camera cam, double wx, double wy, double wz, double height,
                                 int color, int sw, int sh, float fov) {
        double[] a = toCamera(cam, wx, wy, wz);
        double[] b = toCamera(cam, wx, wy + height, wz);
        final double near = 0.15;
        if (a[2] < near && b[2] < near) return;
        if (a[2] < near) a = lerpToNear(a, b, near);
        else if (b[2] < near) b = lerpToNear(b, a, near);
        double[] pa = toScreen(a, sw, sh, fov), pb = toScreen(b, sw, sh, fov);
        double dy = pb[1] - pa[1];
        if (Math.abs(dy) < 2.0) return;
        int rgb = color & 0xFFFFFF;
        int top = (int) Math.max(0, Math.floor(Math.min(pa[1], pb[1])));
        int bottom = (int) Math.min(sh, Math.ceil(Math.max(pa[1], pb[1])));
        for (int row = top; row < bottom; row++) {
            double t = (row - pa[1]) / dy;
            double t2 = (row + 1 - pa[1]) / dy;
            if (t < 0 || t > 1) continue;
            int xa = (int) Math.round(pa[0] + t * (pb[0] - pa[0]));
            int xb = (int) Math.round(pa[0] + t2 * (pb[0] - pa[0]));
            int lo = Math.min(xa, xb), hi = Math.max(xa, xb) + 1;
            if (hi < 0 || lo > sw) continue;
            // brightest at the base of the beam, fading as it climbs
            int core = (int) (210 - 150 * Math.min(1.0, Math.abs(t)));
            draw.fill(lo - 1, row, hi + 1, row + 1, ((core / 4) << 24) | rgb);
            draw.fill(lo, row, hi, row + 1, (core << 24) | rgb);
        }
    }

    private static double[] lerpToNear(double[] behind, double[] front, double near) {
        double t = (near - behind[2]) / (front[2] - behind[2]);
        return new double[]{
                behind[0] + t * (front[0] - behind[0]),
                behind[1] + t * (front[1] - behind[1]),
                near};
    }

    /** World position -> camera space (x = right, y = up, z = forward). */
    private static double[] toCamera(Camera cam, double wx, double wy, double wz) {
        Vec3d c = cam.getPos();
        double rx = wx - c.x, ry = wy - c.y, rz = wz - c.z;
        double yaw = Math.toRadians(cam.getYaw()), pitch = Math.toRadians(cam.getPitch());
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double sx = -Math.cos(yaw), sy = 0.0, sz = -Math.sin(yaw);      // right
        double ux = sy * fz - sz * fy, uy = sz * fx - sx * fz, uz = sx * fy - sy * fx; // up = right x forward
        return new double[]{
                rx * sx + ry * sy + rz * sz,
                rx * ux + ry * uy + rz * uz,
                rx * fx + ry * fy + rz * fz};
    }

    private static double[] toScreen(double[] cs, int sw, int sh, float fov) {
        double tanHalf = Math.tan(Math.toRadians(fov) / 2.0);
        double aspect = sw / (double) sh;
        double ndcX = cs[0] / (cs[2] * tanHalf * aspect);
        double ndcY = cs[1] / (cs[2] * tanHalf);
        return new double[]{(ndcX * 0.5 + 0.5) * sw, (0.5 - ndcY * 0.5) * sh};
    }

    /** Returns {screenX, screenY} or null when the point is behind the camera. */
    private static double[] project(Camera cam, double wx, double wy, double wz, int sw, int sh, float fov) {
        double[] cs = toCamera(cam, wx, wy, wz);
        if (cs[2] < 0.15) return null;
        return toScreen(cs, sw, sh, fov);
    }

    private static String key(net.minecraft.client.option.KeyBinding key) { return key.isPressed() ? "\u25a0" : "\u25a1"; }
    private static String formatTime(int ticks) { int seconds = Math.max(0, ticks) / 20; return String.format("%d:%02d", seconds / 60, seconds % 60); }
}
