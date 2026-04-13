package com.college.frs.utils;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;

/**
 * Factory methods for commonly used UI components and styles.
 * Keeps the View layer clean from repetitive styling code.
 */
public final class UIHelper {

    // ── Colour Palette ────────────────────────────────────────────────────
    public static final Color PRIMARY      = new Color(0x5865F2);
    public static final Color PRIMARY_DARK = new Color(0x404EED);
    public static final Color SUCCESS      = new Color(0x57F287);
    public static final Color DANGER       = new Color(0xED4245);
    public static final Color WARNING      = new Color(0xFEE75C);
    public static final Color BG_DARK      = new Color(0x1E1F22);
    public static final Color BG_CARD      = new Color(0x2B2D31);
    public static final Color BG_SIDEBAR   = new Color(0x1E1F22);
    public static final Color TEXT_PRIMARY = Color.WHITE;
    public static final Color TEXT_MUTED   = new Color(0x949BA4);
    public static final Color ACCENT       = new Color(0x5865F2);

    // ── Fonts ─────────────────────────────────────────────────────────────
    public static final Font FONT_TITLE    = new Font("Segoe UI", Font.BOLD,  24);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.BOLD,  16);
    public static final Font FONT_BODY     = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_SMALL    = new Font("Segoe UI", Font.PLAIN, 11);
    public static final Font FONT_MONO     = new Font("Consolas",  Font.PLAIN, 12);

    /** Create a styled primary action button */
    public static JButton primaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setBackground(PRIMARY);
        btn.setForeground(Color.WHITE);
        btn.setFont(FONT_BODY);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createEmptyBorder(8, 18, 8, 18));
        return btn;
    }

    /** Create a styled danger (red) button */
    public static JButton dangerButton(String text) {
        JButton btn = primaryButton(text);
        btn.setBackground(DANGER);
        return btn;
    }

    /** Create a styled success (green) button */
    public static JButton successButton(String text) {
        JButton btn = primaryButton(text);
        btn.setBackground(SUCCESS);
        btn.setForeground(BG_DARK);
        return btn;
    }

    /** Create a subtle secondary button */
    public static JButton secondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setBackground(new Color(0x3B3D43));
        btn.setForeground(TEXT_PRIMARY);
        btn.setFont(FONT_BODY);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createEmptyBorder(7, 16, 7, 16));
        return btn;
    }

    /** Create a section header label */
    public static JLabel titleLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(FONT_TITLE);
        lbl.setForeground(TEXT_PRIMARY);
        return lbl;
    }

    public static JLabel subtitleLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(FONT_SUBTITLE);
        lbl.setForeground(TEXT_PRIMARY);
        return lbl;
    }

    public static JLabel mutedLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(FONT_SMALL);
        lbl.setForeground(TEXT_MUTED);
        return lbl;
    }

    /** Rounded card panel */
    public static JPanel cardPanel() {
        JPanel p = new JPanel();
        p.setBackground(BG_CARD);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x3B3D43), 1),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        return p;
    }

    /** A horizontal rule separator */
    public static JSeparator separator() {
        JSeparator sep = new JSeparator();
        sep.setForeground(new Color(0x3B3D43));
        return sep;
    }

    /** Styled text field */
    public static JTextField styledTextField() {
        JTextField tf = new JTextField();
        tf.setBackground(new Color(0x1E1F22));
        tf.setForeground(TEXT_PRIMARY);
        tf.setCaretColor(TEXT_PRIMARY);
        tf.setFont(FONT_BODY);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x3B3D43)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        return tf;
    }

    /** Styled combo box */
    public static <T> JComboBox<T> styledCombo(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        cb.setBackground(new Color(0x1E1F22));
        cb.setForeground(TEXT_PRIMARY);
        cb.setFont(FONT_BODY);
        return cb;
    }

    /** Status badge label */
    public static JLabel badge(String text, Color bg) {
        JLabel lbl = new JLabel(" " + text + " ");
        lbl.setFont(FONT_SMALL);
        lbl.setForeground(Color.WHITE);
        lbl.setOpaque(true);
        lbl.setBackground(bg);
        lbl.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        return lbl;
    }

    /** Show a styled information dialog */
    public static void showInfo(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, "Info", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void showError(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, "Error", JOptionPane.ERROR_MESSAGE);
    }

    public static boolean confirm(Component parent, String msg) {
        return JOptionPane.showConfirmDialog(parent, msg, "Confirm",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    private UIHelper() {}
}
