package com.mergeclient.pvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;

/** Selects the saved launcher identity for the next launch; it never fakes a live session swap. */
public final class AccountSwitcherScreen extends Screen {
    private record Account(String name, String type) {}
    private static final int PANEL = 0xEF151820, CARD = 0xFF202936;
    private final List<Account> accounts = new ArrayList<>();
    private String selected = "";
    private String status = "Choose the account MergeClient should use next time it launches.";

    public AccountSwitcherScreen() { super(Component.literal("MergeClient Account Switcher")); loadSnapshot(); }
    private Path configDir() { return Minecraft.getInstance().gameDirectory.toPath().resolve("config"); }
    private void loadSnapshot() {
        Properties p = new Properties();
        try (var in = Files.newInputStream(configDir().resolve("mergeclient-accounts.properties"))) {
            p.load(in); selected = decode(p.getProperty("selectedB64", ""));
            int count = Math.max(0, Math.min(32, Integer.parseInt(p.getProperty("account.count", "0"))));
            for (int i = 0; i < count; i++) {
                String name = decode(p.getProperty("account." + i + ".nameB64", ""));
                String type = p.getProperty("account." + i + ".type", "offline");
                if (!name.isBlank()) accounts.add(new Account(name, type));
            }
        } catch (Exception ignored) { status = "Account list unavailable. Launch Minecraft from MergeClient to sync saved accounts."; }
    }
    private static String decode(String s) { try { return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8); } catch (Exception ignored) { return ""; } }
    private void requestSwitch(Account a) {
        if (a.name().equals(selected)) { status = a.name() + " is the account used for this session."; return; }
        try {
            Files.createDirectories(configDir());
            Files.writeString(configDir().resolve("mergeclient-account-switch-request.txt"), a.name(), StandardCharsets.UTF_8);
            status = "Selected " + a.name() + " for next launch. Close Minecraft, then relaunch MergeClient to authenticate as this account.";
        } catch (IOException error) { status = "Could not save account choice: " + error.getMessage(); }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0xA8000000);
        int w = Math.min(440, width - 32), x = (width - w) / 2;
        int h = Math.min(height - 36, 110 + accounts.size() * 38), y = (height - h) / 2;
        Gfx.round(c, x, y, w, h, 9, PANEL);
        Gfx.text(c, "ACCOUNT SWITCHER", x + 18, y + 16, 0xFFF4F6FA, true);
        Gfx.text(c, "Saved MergeClient accounts", x + 18, y + 34, 0xFF9BA8B8, false);
        int ry = y + 58;
        for (Account a : accounts) {
            boolean hover = mx >= x + 14 && mx < x + w - 14 && my >= ry && my < ry + 32;
            Gfx.round(c, x + 14, ry, w - 28, 32, 5, a.name().equals(selected) ? 0xFF284038 : hover ? 0xFF2B3543 : CARD);
            Gfx.text(c, a.name(), x + 25, ry + 6, 0xFFF3F5F8, true);
            Gfx.text(c, a.type().equalsIgnoreCase("microsoft") ? "MICROSOFT" : "OFFLINE", x + 25, ry + 18, 0xFF9AA6B5, false);
            Gfx.text(c, a.name().equals(selected) ? "CURRENT" : "SELECT", x + w - 84, ry + 11, a.name().equals(selected) ? 0xFF9FE0B2 : MergeClientPvP.accent(), true);
            ry += 38;
        }
        if (accounts.isEmpty()) Gfx.text(c, "No saved accounts were found in this launch snapshot.", x + 18, ry + 8, 0xFFFFC56B, false);
        Gfx.text(c, status, x + 18, y + h - 40, 0xFFD2D9E2, false);
        Gfx.text(c, "ESC  CLOSE", x + w - 92, y + h - 20, 0xFF8C98A8, true);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x(), my = event.y();
            int w = Math.min(440, width - 32), x = (width - w) / 2;
            int h = Math.min(height - 36, 110 + accounts.size() * 38), y = (height - h) / 2;
            int ry = y + 58;
            for (Account a : accounts) {
                if (mx >= x + 14 && mx < x + w - 14 && my >= ry && my < ry + 32) { requestSwitch(a); return true; }
                ry += 38;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
    @Override public boolean isPauseScreen() { return false; }
}
