package io.packdiff;

import com.formdev.flatlaf.FlatDarkLaf;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import static io.packdiff.Comparison.Status;

final class Theme {
    static final Color BASE = new Color(0x101419);
    static final Color PANEL = new Color(0x191F27);
    static final Color LINE = new Color(0x303944);
    static final Color TEXT = new Color(0xF1F5FA);
    static final Color MUTED = new Color(0xA6B4C4);
    static final Color MINT = new Color(0x6EE6BB);
    static final Color RED = new Color(0xFF979C);
    static final Color BLUE = new Color(0x95BFFF);
    static final Color GOLD = new Color(0xF4C477);

    static void install() {
        System.setProperty("flatlaf.useNativeLibrary", "false");
        FlatDarkLaf.setup();
        UIManager.put("defaultFont", new javax.swing.plaf.FontUIResource("Dialog", Font.PLAIN, 14));
        UIManager.put("Component.arc", 14);
        UIManager.put("Button.arc", 14);
        UIManager.put("TextComponent.arc", 14);
        UIManager.put("Button.background", PANEL);
        UIManager.put("Button.foreground", TEXT);
        UIManager.put("Button.borderColor", LINE);
        UIManager.put("Component.focusColor", MINT);
        UIManager.put("Component.focusedBorderColor", MINT);
        UIManager.put("Component.borderColor", LINE);
        UIManager.put("TableHeader.background", PANEL);
        UIManager.put("TableHeader.foreground", MUTED);
        UIManager.put("Table.selectionBackground", new Color(0x244238));
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("Table.background", PANEL);
        UIManager.put("Table.foreground", TEXT);
        UIManager.put("TextField.background", PANEL);
        UIManager.put("ComboBox.background", PANEL);
        UIManager.put("ScrollPane.background", PANEL);
    }

    static Color color(Status status) {
        return switch (status) {
            case ADDED -> MINT;
            case REMOVED -> RED;
            case REPACKED -> GOLD;
            case UNCHANGED -> MUTED;
            default -> BLUE;
        };
    }

    static EmptyBorder pad(int top, int left, int bottom, int right) {
        return new EmptyBorder(top, left, bottom, right);
    }

    static JPanel panel(LayoutManager layout) {
        var result = new JPanel(layout);
        result.setOpaque(false);
        return result;
    }

    static JLabel label(String text, int size, Color color, boolean bold) {
        var label = new JLabel();
        label.putClientProperty("html.disable", true);
        label.setText(text);
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size));
        return label;
    }

    static JButton button(String text, Runnable action) {
        var button = new JButton(text);
        button.setMargin(new Insets(7, 14, 7, 14));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> action.run());
        return button;
    }

    static void accent(JButton button, boolean on) {
        button.setBackground(on ? MINT : PANEL);
        button.setForeground(on ? BASE : TEXT);
        button.setFont(button.getFont().deriveFont(Font.BOLD));
    }

    static BufferedImage logo(int size) {
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(size / 64d, size / 64d);
        g.setColor(MINT);
        g.fillRoundRect(0, 0, 64, 64, 16, 16);
        g.setColor(BASE);
        g.fillPolygon(new int[]{11,32,53,32}, new int[]{20,9,20,31}, 4);
        g.fillPolygon(new int[]{11,30,30,11}, new int[]{25,35,56,45}, 4);
        g.fillPolygon(new int[]{34,53,53,34}, new int[]{35,25,45,56}, 4);
        g.setColor(MINT);
        g.fillRect(15, 38, 11, 3);
        g.fillRect(38, 38, 11, 3);
        g.fillRect(42, 34, 3, 11);
        g.dispose();
        return image;
    }
}
