package com.mergeclient.pvp;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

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
    private static final int PANEL = 0xEF151820, CARD = 0xFF202936, LINE = 0xFF394656;
    private final List<Account> accounts = new ArrayList<>();
    private String selected = "";
    private String status = "Choose the account MergeClient should use next time it launches.";

    public AccountSwitcherScreen() {
        super(Text.literal("MergeClient Account Switcher"));
        loadSnapshot();
    }

    private Path configDir() { return MinecraftClient.getInstance().runDirectory.toPath().resolve("config"); }

    private void loadSnapshot() {
        Properties p = new Properties();
        try (var in = Files.newInputStream(configDir().resolve("mergeclient-accounts.properties"))) {
            p.load(in);
            selected = decode(p.getProperty("selectedB64", ""));
            int count = Math.max(0, Math.min(32, Integer.parseInt(p.getProperty("account.count", "0"))));
            for (int i = 0; i < count; i++) {
                String name = decode(p.getProperty("account." + i + ".nameB64", ""));
                String type = p.getProperty("account." + i + ".type", "offline");
                if (!name.isBlank()) accounts.add(new Account(name, type));
            }
        } catch (Exception ignored) {
            status = "Account list unavailable. Launch Minecraft from MergeClient to sync saved accounts.";
        }
    }

    private static String decode(String text) {
        try { return new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8); }
        catch (Exception ignored) { return ""; }
    }

    private void requestSwitch(Account account) {
        if (account.name().equals(selected)) {
            status = account.name() + " is the account used for this session.";
            return;
        }
        try {
            Files.createDirectories(configDir());
            Files.writeString(configDir().resolve("mergeclient-account-switch-request.txt"), account.name(), StandardCharsets.UTF_8);
            status = "Saved " + account.name() + " for next launch. Close and relaunch MergeClient to switch.";
        } catch (IOException error) {
            status = "Could not save account choice: " + error.getMessage();
        }
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0xA8000000);
        int panelW = Math.min(440, width - 32), x = (width - panelW) / 2;
        int panelH = Math.min(height - 36, 110 + accounts.size() * 38), y = (height - panelH) / 2;
        Gfx.round(c, x, y, panelW, panelH, 9, PANEL);
        Gfx.text(c, "ACCOUNT SWITCHER", x + 18, y + 16, 0xFFF4F6FA, true);
        Gfx.text(c, "Saved MergeClient accounts", x + 18, y + 34, 0xFF9BA8B8, false);
        int rowY = y + 58;
        for (Account account : accounts) {
            boolean hover = mx >= x + 14 && mx < x + panelW - 14 && my >= rowY && my < rowY + 32;
            int fill = account.name().equals(selected) ? 0xFF284038 : hover ? 0xFF2B3543 : CARD;
            Gfx.round(c, x + 14, rowY, panelW - 28, 32, 5, fill);
            Gfx.text(c, account.name(), x + 25, rowY + 6, 0xFFF3F5F8, true);
            Gfx.text(c, account.type().equalsIgnoreCase("microsoft") ? "MICROSOFT" : "OFFLINE",
                    x + 25, rowY + 18, 0xFF9AA6B5, false);
            Gfx.text(c, account.name().equals(selected) ? "CURRENT" : "SELECT",
                    x + panelW - 84, rowY + 11, account.name().equals(selected) ? 0xFF9FE0B2 : MergeClientPvP.accent(), true);
            rowY += 38;
        }
        if (accounts.isEmpty()) Gfx.text(c, "No saved accounts were found in this launch snapshot.", x + 18, rowY + 8, 0xFFFFC56B, false);
        Gfx.text(c, status, x + 18, y + panelH - 40, 0xFFD2D9E2, false);
        Gfx.text(c, "ESC  CLOSE", x + panelW - 92, y + panelH - 20, 0xFF8C98A8, true);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            int panelW = Math.min(440, width - 32), x = (width - panelW) / 2;
            int panelH = Math.min(height - 36, 110 + accounts.size() * 38), y = (height - panelH) / 2;
            int rowY = y + 58;
            for (Account account : accounts) {
                if (mx >= x + 14 && mx < x + panelW - 14 && my >= rowY && my < rowY + 32) {
                    requestSwitch(account);
                    return true;
                }
                rowY += 38;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override public boolean shouldPause() { return false; }
}
