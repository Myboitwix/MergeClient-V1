package com.mergeclient.pvp;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Properties;
import net.minecraft.resources.Identifier;

public final class MergeClientPvP implements ClientModInitializer {
    public static final String MOD_ID = "mergeclient_pvp";
    public static final String VERSION = "1.1.15";
    public static final int DEFAULT_ACCENT = 0xFFB36BFF;

    /** Color palette shared by the menu, waypoints and the accent picker. */
    public static final int[] PALETTE = {
            0xFFFFD84A, 0xFFFFB52E, 0xFFFFE08A, 0xFFFF9F43,
            0xFFFF6B3D, 0xFFFF5F6D, 0xFFFFC857, 0xFFF2F3F5
    };

    public static KeyMapping openMenu;
    public static KeyMapping zoomKey;
    public static KeyMapping freelookKey;
    public static KeyMapping fullbrightKey;
    private static final KeyMapping.Category KEY_CATEGORY =
            KeyMapping.Category.register(Identifier.parse(MOD_ID + ":controls"));
    private static boolean freelook;
    private static float freeYaw, freePitch;
    private static CameraType savedCameraType;
    public static final Properties OPTIONS = new Properties();
    public static final List<Waypoint> WAYPOINTS = new ArrayList<>();
    private static final Deque<Long> LEFT_CLICKS = new ArrayDeque<>();
    private static final Deque<Long> RIGHT_CLICKS = new ArrayDeque<>();
    private static Path configFile;
    private static int combo;
    private static int lastHitAge = -1000;
    private static Entity lastHitEntity;
    private static int lastHitEntityAge = -1000;
    private static final ComboTracker COMBO_TRACKER = new ComboTracker();
    private static boolean rightShiftDown;
    private static boolean wasAlive = true;
    private static final long SESSION_STARTED_AT = System.currentTimeMillis();

    // ---- zoom state (advanced every rendered frame, not every tick) ----
    private static double zoomLog = 0.0;          // ln(current magnification)
    private static long zoomLastNanos = 0L;
    private static boolean zoomDirty = false;
    private static boolean zoomWasHeld = false;
    private static boolean fovLatched = false;
    private static float worldFov = 70.0f;        // FOV used for the world this frame (after zoom)

    @Override
    public void onInitializeClient() {
        configFile = Minecraft.getInstance().gameDirectory.toPath().resolve("config/mergeclient-pvp.properties");
        loadConfig();
        migrateHudPositions();
        openMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.mergeclient.open_menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
                KEY_CATEGORY));
        // New translation key so a previously saved "C" binding from 0.5.0 does not override the new Z default.
        zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.mergeclient.zoom_z", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z,
                KEY_CATEGORY));
        freelookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.mergeclient.freelook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT,
                KEY_CATEGORY));
        fullbrightKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.mergeclient.fullbright", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B,
                KEY_CATEGORY));
        System.out.println("[MergeClient PvP] " + VERSION + " loaded for Minecraft 26.2. Menu: Right Shift. Zoom: Z.");

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.gui.screen() instanceof TitleScreen && !(client.gui.screen() instanceof MergeTitleScreen)) {
                client.gui.setScreen(new MergeTitleScreen());
            }
            boolean toggle = openMenu.consumeClick();

            if (toggle && client.gui.screen() == null) {
                client.gui.setScreen(new MergeMenuScreen());
            } else if (toggle && client.gui.screen() instanceof MergeMenuScreen menu) {
                // Right Shift is also a typing key; never close the menu while the user is typing in a field.
                if (!menu.isTyping()) menu.onClose();
            } else if (toggle && client.gui.screen() instanceof HudEditorScreen) {
                client.gui.setScreen(null);
            }

            while (fullbrightKey.consumeClick()) {
                boolean on = !enabled("visual.fullbright", false);
                setEnabled("visual.fullbright", on);
                if (client.player != null) client.player.sendOverlayMessage(Component.literal("Full Bright " + (on ? "ON" : "OFF")));
            }
            updateFreelook(client);

            pruneClicks(LEFT_CLICKS);
            pruneClicks(RIGHT_CLICKS);
            if (client.player != null) {
                COMBO_TRACKER.expire(client.player.tickCount);
                combo = COMBO_TRACKER.count();
                if (client.options.keyAttack.isDown()
                        && !(client.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                        && hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) {
                    resetCombo();
                }
            }

            // Persist a scroll-adjusted zoom level once the zoom key is released (no disk writes while scrolling).
            boolean held = zoomHeld();
            if (zoomWasHeld && !held && zoomDirty) { saveConfig(); zoomDirty = false; }
            zoomWasHeld = held;

            if (client.player != null && client.level != null) {
                if (enabled("movement.toggle_sprint", false)
                        && client.options.keyUp.isDown()
                        && !client.options.keyShift.isDown()
                        && !client.player.isInWater()) {
                    client.player.setSprinting(true);
                }
                trackDeath(client);
            }
        });
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            Minecraft client = Minecraft.getInstance();
            if (player == client.player && world == client.level
                    && hand == net.minecraft.world.InteractionHand.MAIN_HAND && target instanceof LivingEntity living) {
                lastHitEntity = living;
                lastHitEntityAge = player.tickCount;
                if (target instanceof Player && COMBO_TRACKER.register(target, player.tickCount)) {
                    combo = COMBO_TRACKER.count();
                    lastHitAge = player.tickCount;
                }
            }
            return InteractionResult.PASS;
        });
        HudElementRegistry.addLast(Identifier.parse(MOD_ID + ":pvp_hud"),
                (draw, tickDelta) -> {
                    try {
                        PvPHud.render(Minecraft.getInstance(), draw);
                    } catch (Throwable error) {
                        PvPHud.disableForSession(error);
                    }
                });
    }

    /** One-time migration from old saved top-left widget positions to the separated default layout. */
    private static void migrateHudPositions() {
        if (Boolean.parseBoolean(OPTIONS.getProperty("hud.layout.migrated.1.1.15", "false"))) return;
        for (String key : new ArrayList<>(OPTIONS.stringPropertyNames())) {
            if (key.startsWith("hud.pos.")) OPTIONS.remove(key);
        }
        OPTIONS.setProperty("hud.layout.migrated.1.1.15", "true");
        saveConfig();
    }

    // ------------------------------------------------------------------ options
    public static boolean enabled(String key, boolean fallback) { return Boolean.parseBoolean(OPTIONS.getProperty(key, Boolean.toString(fallback))); }
    public static void setEnabled(String key, boolean value) { OPTIONS.setProperty(key, Boolean.toString(value)); saveConfig(); }
    public static int number(String key, int fallback) {
        try { return Integer.parseInt(OPTIONS.getProperty(key, Integer.toString(fallback))); }
        catch (NumberFormatException e) {
            System.err.println("[MergeClient PvP] Invalid integer setting '" + key + "': " + e.getMessage());
            return fallback;
        }
    }
    public static void setNumber(String key, int value) { OPTIONS.setProperty(key, Integer.toString(value)); saveConfig(); }
    /** Updates a value without touching the disk (used while dragging sliders). Call saveConfig() afterwards. */
    public static void setNumberQuiet(String key, int value) { OPTIONS.setProperty(key, Integer.toString(value)); }
    public static void toggleQuiet(String key, boolean value) { OPTIONS.setProperty(key, Boolean.toString(value)); }
    public static int accent() { return 0xFF000000 | number("ui.accent", DEFAULT_ACCENT); }
    public static void openPvpMenu() { Minecraft.getInstance().gui.setScreen(new MergeMenuScreen()); }

    // ------------------------------------------------------------------ clicks / combo
    public static void recordClick(int button) {
        long now = System.currentTimeMillis();
        (button == 0 ? LEFT_CLICKS : RIGHT_CLICKS).addLast(now);
    }
    public static int cps(int button) { Deque<Long> q = button == 0 ? LEFT_CLICKS : RIGHT_CLICKS; pruneClicks(q); return q.size(); }
    private static void pruneClicks(Deque<Long> q) { long cutoff = System.currentTimeMillis() - 1000; while (!q.isEmpty() && q.peekFirst() < cutoff) q.removeFirst(); }
    public static int combo() { return combo; }
    public static int lastHitAge() { return lastHitAge; }
    /** Enables a real per-entity glow outline briefly after hitting any living mob, animal or player. */
    public static boolean isHitColorTarget(Entity entity) {
        Minecraft client = Minecraft.getInstance();
        return entity != null && entity == lastHitEntity && client.player != null
                && client.player.tickCount - lastHitEntityAge >= 0 && client.player.tickCount - lastHitEntityAge <= 8
                && enabled("visual.hit_color", false);
    }
    public static int hitColor() { return number("visual.hit_color_value", 0xFFFF4F72) & 0xFFFFFF; }
    public static String sessionElapsed() {
        long seconds = Math.max(0L, (System.currentTimeMillis() - SESSION_STARTED_AT) / 1000L);
        long hours = seconds / 3600L, minutes = (seconds % 3600L) / 60L, secs = seconds % 60L;
        return hours > 0 ? String.format("%d:%02d:%02d", hours, minutes, secs)
                : String.format("%02d:%02d", minutes, secs);
    }
    private static void resetCombo() {
        COMBO_TRACKER.reset();
        combo = 0;
        lastHitAge = -1000;
    }

    // ------------------------------------------------------------------ zoom
    private static boolean zoomHeld() {
        Minecraft mc = Minecraft.getInstance();
        return zoomKey != null && enabled("visual.zoom", true) && zoomKey.isDown()
                && mc.gui.screen() == null && mc.level != null;
    }

    /** Zoom magnification the player has chosen, e.g. 3.5 for 3.5x. */
    public static double zoomLevel() {
        return Math.max(1.5, Math.min(15.0, number("zoom.level10", 35) / 10.0));
    }

    /** True while the zoom is engaged (including the ease-out), used to hide the hand. */
    public static boolean zoomActive() { return zoomLog > 0.02; }

    /** Called by the mouse mixin. Returns true if the scroll was consumed by the zoom. */
    public static boolean onZoomScroll(double vertical) {
        if (vertical == 0.0 || !zoomHeld() || !enabled("zoom.scroll", true)) return false;
        int level = number("zoom.level10", 35);
        int next = (int) Math.round(level * (vertical > 0 ? 1.12 : 1.0 / 1.12));
        if (next == level) next += vertical > 0 ? 1 : -1;
        next = Math.max(15, Math.min(150, next));
        setNumberQuiet("zoom.level10", next);
        zoomDirty = true;
        return true;
    }

    /** Called at the start of every rendered frame (GameRenderer.render). */
    public static void beginFrame() { fovLatched = false; }

    /**
     * Called from the GameRenderer.getFov hook. Advances the zoom animation using real elapsed time, so it is
     * perfectly smooth at any frame rate, and converts the magnification to a FOV with true perspective
     * (tan-based) instead of a stepped integer FOV.
     */
    public static float applyZoom(float fovDegrees) {
        long now = System.nanoTime();
        double dt = zoomLastNanos == 0L ? 0.0 : Math.min(0.1, (now - zoomLastNanos) / 1.0e9);
        zoomLastNanos = now;
        double target = zoomHeld() ? Math.log(zoomLevel()) : 0.0;
        double speed = Math.max(4, Math.min(30, number("zoom.speed", 12)));
        zoomLog += (target - zoomLog) * (1.0 - Math.exp(-speed * dt));
        if (Math.abs(target - zoomLog) < 0.0005) zoomLog = target;
        float result = fovDegrees;
        if (zoomLog > 0.0005) {
            double half = Math.toRadians(fovDegrees) / 2.0;
            result = (float) Math.toDegrees(2.0 * Math.atan(Math.tan(half) / Math.exp(zoomLog)));
        }
        if (!fovLatched) { worldFov = result; fovLatched = true; }
        return result;
    }

    /** FOV (degrees) the world was rendered with this frame; used to project waypoints onto the screen. */
    public static float worldFov() { return worldFov; }

    // ------------------------------------------------------------------ full bright
    // ------------------------------------------------------------------ freelook
    private static void updateFreelook(Minecraft client) {
        boolean want = client.player != null && client.gui.screen() == null
                && enabled("visual.freelook", true) && freelookKey.isDown();
        if (want && !freelook) {
            freeYaw = client.player.getYRot(1.0f);
            freePitch = client.player.getXRot(1.0f);
            savedCameraType = client.options.getCameraType();
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            freelook = true;
        } else if (!want && freelook) {
            client.options.setCameraType(savedCameraType);
            freelook = false;
        }
    }

    /** Called by the entity mixin. Returns true if the mouse movement was used by freelook. */
    public static boolean freelookTurn(Object entity, double dx, double dy) {
        if (!freelook || entity != Minecraft.getInstance().player) return false;
        freeYaw += (float) dx * 0.15f;
        freePitch = Math.max(-90f, Math.min(90f, freePitch + (float) dy * 0.15f));
        return true;
    }

    public static boolean freelookActive() { return freelook; }
    public static float freelookYaw() { return freeYaw; }
    public static float freelookPitch() { return freePitch; }

    // ------------------------------------------------------------------ waypoints
    public static void addWaypoint(String name, Minecraft client) {
        if (client.player == null || client.level == null) return;
        addWaypoint(name, client.player.getX(), client.player.getY(), client.player.getZ(), client);
    }

    public static void addWaypoint(String name, double x, double y, double z, Minecraft client) {
        if (client.level == null) return;
        int color = 0xFF000000 | number("waypoint.defaultColor", PALETTE[0]);
        WAYPOINTS.add(new Waypoint(name, x, y, z, client.level.dimension().identifier().toString(), color, true, false));
        saveConfig();
    }

    public static void updateWaypoint(int index, String name, double x, double y, double z) {
        if (index < 0 || index >= WAYPOINTS.size()) return;
        Waypoint waypoint = WAYPOINTS.get(index);
        WAYPOINTS.set(index, new Waypoint(name, x, y, z, waypoint.dimension(), waypoint.color(),
                waypoint.visible(), waypoint.death()));
        saveConfig();
    }

    public static void removeWaypoint(int index) {
        if (index >= 0 && index < WAYPOINTS.size()) { WAYPOINTS.remove(index); saveConfig(); }
    }

    public static void setWaypointColor(int index, int color) {
        if (index < 0 || index >= WAYPOINTS.size()) return;
        Waypoint o = WAYPOINTS.get(index);
        WAYPOINTS.set(index, new Waypoint(o.name(), o.x(), o.y(), o.z(), o.dimension(), 0xFF000000 | (color & 0xFFFFFF), o.visible(), o.death()));
        saveConfig();
    }

    public static void setWaypointVisible(int index, boolean visible) {
        if (index < 0 || index >= WAYPOINTS.size()) return;
        Waypoint o = WAYPOINTS.get(index);
        WAYPOINTS.set(index, new Waypoint(o.name(), o.x(), o.y(), o.z(), o.dimension(), o.color(), visible, o.death()));
        saveConfig();
    }

    private static void trackDeath(Minecraft client) {
        boolean alive = client.player.isAlive() && client.player.getHealth() > 0.0f;
        if (wasAlive && !alive && enabled("waypoints.enabled", true) && enabled("waypoints.death", true)) {
            WAYPOINTS.removeIf(Waypoint::death);
            WAYPOINTS.add(new Waypoint("Latest Death", client.player.getX(), client.player.getY(), client.player.getZ(),
                    client.level.dimension().identifier().toString(), 0xFFFF5F6D, true, true));
            saveConfig();
        }
        wasAlive = alive;
    }

    // ------------------------------------------------------------------ config
    private static void loadConfig() {
        try { if (Files.exists(configFile)) try (var in = Files.newInputStream(configFile)) { OPTIONS.load(in); } }
        catch (IOException e) {
            System.err.println("[MergeClient PvP] Could not load settings from " + configFile + ": " + e.getMessage());
        }
        HudScale.migrate(OPTIONS);
        WAYPOINTS.clear();
        int count = number("waypoint.count", 0);
        for (int i = 0; i < count; i++) {
            String raw = OPTIONS.getProperty("waypoint." + i, "");
            String[] p = raw.split("\\|", 8);
            if (p.length >= 5) try {
                int color = p.length >= 6 ? (int) Long.parseLong(p[5], 16) : PALETTE[0];
                boolean visible = p.length < 7 || Boolean.parseBoolean(p[6]);
                boolean death = p.length >= 8 && Boolean.parseBoolean(p[7]);
                WAYPOINTS.add(new Waypoint(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]),
                        Double.parseDouble(p[3]), p[4], color, visible, death));
            } catch (NumberFormatException e) {
                System.err.println("[MergeClient PvP] Skipping invalid saved waypoint " + i + ": " + e.getMessage());
            }
        }
    }

    public static void saveConfig() {
        // Drop stale waypoint entries first so removed waypoints do not linger in the file.
        for (int i = WAYPOINTS.size(); OPTIONS.containsKey("waypoint." + i); i++) OPTIONS.remove("waypoint." + i);
        OPTIONS.setProperty("waypoint.count", Integer.toString(WAYPOINTS.size()));
        for (int i = 0; i < WAYPOINTS.size(); i++) OPTIONS.setProperty("waypoint." + i, WAYPOINTS.get(i).serialize());
        try { Files.createDirectories(configFile.getParent()); try (var out = Files.newOutputStream(configFile)) { OPTIONS.store(out, "MergeClient PvP settings"); } }
        catch (IOException e) {
            System.err.println("[MergeClient PvP] Could not save settings to " + configFile + ": " + e.getMessage());
        }
    }

    public record Waypoint(String name, double x, double y, double z, String dimension, int color, boolean visible, boolean death) {
        public String serialize() {
            return name.replace("|", "_") + "|" + x + "|" + y + "|" + z + "|" + dimension + "|"
                    + Integer.toHexString(color) + "|" + visible + "|" + death;
        }
        public double distanceTo(Player p) { double dx = x - p.getX(), dy = y - p.getY(), dz = z - p.getZ(); return Math.sqrt(dx * dx + dy * dy + dz * dz); }
    }
}
