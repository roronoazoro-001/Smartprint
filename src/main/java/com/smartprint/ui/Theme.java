package com.smartprint.ui;

import com.formdev.flatlaf.FlatDarkLaf;

import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;

/**
 * Central SmartPrint dark operations-console design system matching the reference screenshots.
 */
public final class Theme {
    // Core Surfaces
    public static final Color BG_APP = new Color(0x08, 0x0D, 0x1A);
    public static final Color BG_SIDEBAR = new Color(0x0B, 0x11, 0x20);
    public static final Color BG_TOPBAR = new Color(0x0B, 0x11, 0x20);
    public static final Color BG_CARD = new Color(0x10, 0x18, 0x29);
    public static final Color BG_CARD_ALT = new Color(0x13, 0x1D, 0x33);
    public static final Color BG_INPUT = new Color(0x0D, 0x14, 0x24);
    public static final Color BORDER = new Color(0x1E, 0x29, 0x3B);
    public static final Color BORDER_ACTIVE = new Color(0x25, 0x63, 0xEB);

    // Typography
    public static final Color TEXT_PRIMARY = new Color(0xF8, 0xFA, 0xFC);
    public static final Color TEXT_SECONDARY = new Color(0x94, 0xA3, 0xB8);
    public static final Color TEXT_MUTED = new Color(0x64, 0x74, 0x8B);

    // Brand & Status Accents
    public static final Color ACCENT_BLUE = new Color(0x25, 0x63, 0xEB);
    public static final Color ACCENT_BLUE_LIGHT = new Color(0x60, 0xA5, 0xFA);
    public static final Color NAV_ACTIVE_BG = new Color(0x14, 0x24, 0x47);

    public static final Color GREEN = new Color(0x10, 0xB9, 0x81);
    public static final Color GREEN_BG = new Color(0x06, 0x2E, 0x24);
    public static final Color AMBER = new Color(0xF5, 0x9E, 0x0B);
    public static final Color AMBER_BG = new Color(0x36, 0x24, 0x0A);
    public static final Color RED = new Color(0xEF, 0x44, 0x44);
    public static final Color RED_BG = new Color(0x3B, 0x12, 0x19);
    public static final Color SLATE = new Color(0x64, 0x74, 0x8B);
    public static final Color SLATE_BG = new Color(0x1E, 0x29, 0x3B);

    // LCD Emulator
    public static final Color LCD_BG = new Color(0x06, 0x35, 0x1B);
    public static final Color LCD_BORDER = new Color(0x14, 0x53, 0x2D);
    public static final Color LCD_TEXT = new Color(0x4A, 0xDE, 0x80);

    // Fonts
    public static final Font FONT_BRAND = new Font("Segoe UI", Font.BOLD, 16);
    public static final Font FONT_OVERLINE = new Font("Segoe UI", Font.BOLD, 11);
    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 26);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_CARD_TITLE = new Font("Segoe UI", Font.BOLD, 16);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BODY_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_KPI = new Font("Segoe UI", Font.BOLD, 28);
    public static final Font FONT_MONO = new Font("Consolas", Font.PLAIN, 12);
    public static final Font FONT_LCD = new Font("Consolas", Font.BOLD, 16);

    private Theme() {
    }

    public static void install() {
        FlatDarkLaf.setup();
        UIManager.put("Panel.background", BG_APP);
        UIManager.put("OptionPane.background", BG_CARD);
        UIManager.put("OptionPane.messageForeground", TEXT_PRIMARY);
        UIManager.put("TextField.background", BG_INPUT);
        UIManager.put("TextField.foreground", TEXT_PRIMARY);
        UIManager.put("PasswordField.background", BG_INPUT);
        UIManager.put("PasswordField.foreground", TEXT_PRIMARY);
        UIManager.put("ComboBox.background", BG_INPUT);
        UIManager.put("ComboBox.foreground", TEXT_PRIMARY);
        UIManager.put("Table.background", BG_CARD);
        UIManager.put("Table.foreground", TEXT_PRIMARY);
        UIManager.put("Table.selectionBackground", NAV_ACTIVE_BG);
        UIManager.put("Table.selectionForeground", TEXT_PRIMARY);
        UIManager.put("Table.gridColor", BORDER);
        UIManager.put("TableHeader.background", BG_CARD);
        UIManager.put("TableHeader.foreground", TEXT_MUTED);
        UIManager.put("ScrollBar.thumb", BORDER);
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("TextComponent.arc", 8);
    }
}
