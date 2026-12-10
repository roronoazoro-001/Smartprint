package com.smartprint.ui.components;

import com.smartprint.ui.Theme;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import java.awt.Dimension;

/**
 * Green backlit 16x2 I2C LCD emulator widget matching the SmartPrint Command Center and Hardware views.
 */
public class LcdEmulatorPanel extends RoundedPanel {
    private final JLabel line1Label = new JLabel("SMART PRINT MGR");
    private final JLabel line2Label = new JLabel("Q:00 READY");

    public LcdEmulatorPanel(boolean large) {
        super(null, 12, Theme.LCD_BG, Theme.LCD_BORDER);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        int padV = large ? 22 : 12;
        int padH = large ? 24 : 16;
        setBorder(BorderFactory.createEmptyBorder(padV, padH, padV, padH));

        line1Label.setFont(large ? Theme.FONT_LCD.deriveFont(20f) : Theme.FONT_LCD.deriveFont(14f));
        line1Label.setForeground(Theme.LCD_TEXT);
        line2Label.setFont(large ? Theme.FONT_LCD.deriveFont(19f) : Theme.FONT_LCD.deriveFont(13f));
        line2Label.setForeground(Theme.LCD_TEXT);

        add(line1Label);
        add(Box.createRigidArea(new Dimension(0, large ? 8 : 4)));
        add(line2Label);
    }

    public void updateLines(String line1, String line2) {
        line1Label.setText(line1 == null || line1.isBlank() ? "SMART PRINT MGR" : line1);
        line2Label.setText(line2 == null || line2.isBlank() ? "Q:00 READY" : line2);
    }
}
