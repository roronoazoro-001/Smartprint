package com.smartprint.ui.components;

import com.smartprint.ui.Theme;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Pill-shaped status badge for PrintJob, Printer, and ESP32 states.
 */
public class StatusBadge extends JLabel {
    private Color pillBg = Theme.SLATE_BG;
    private Color pillBorder = Theme.BORDER;

    public StatusBadge(String text) {
        super(text);
        setFont(Theme.FONT_SMALL);
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        setStatus(text);
    }

    public void setStatus(String status) {
        setText(formatLabel(status));
        String upper = status == null ? "" : status.toUpperCase();
        switch (upper) {
            case "COMPLETED", "READY", "NOMINAL", "CONNECTED" -> {
                pillBg = Theme.GREEN_BG;
                pillBorder = new Color(0x10, 0xB9, 0x81, 110);
                setForeground(Theme.GREEN);
            }
            case "PRINTING", "BUSY", "ACTIVE" -> {
                pillBg = Theme.NAV_ACTIVE_BG;
                pillBorder = new Color(0x3B, 0x82, 0xF6, 140);
                setForeground(Theme.ACCENT_BLUE_LIGHT);
            }
            case "PENDING", "PAUSED", "SIMULATION" -> {
                pillBg = Theme.AMBER_BG;
                pillBorder = new Color(0xF5, 0x9E, 0x0B, 120);
                setForeground(Theme.AMBER);
            }
            case "FAILED", "UNAVAILABLE", "ERROR", "DISCONNECTED" -> {
                pillBg = Theme.RED_BG;
                pillBorder = new Color(0xEF, 0x44, 0x44, 130);
                setForeground(Theme.RED);
            }
            default -> {
                pillBg = Theme.SLATE_BG;
                pillBorder = Theme.BORDER;
                setForeground(Theme.TEXT_SECONDARY);
            }
        }
        repaint();
    }

    private String formatLabel(String s) {
        if (s == null || s.isBlank()) {
            return "Unknown";
        }
        String lower = s.toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(pillBg);
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
        g2.setColor(pillBorder);
        g2.setStroke(new BasicStroke(1f));
        g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
        g2.dispose();
        super.paintComponent(g);
    }
}
