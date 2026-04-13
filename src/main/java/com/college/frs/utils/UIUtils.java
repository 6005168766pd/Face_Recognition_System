package com.college.frs.utils;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;

/**
 * Centralised UI constants and factory methods.
 */
public final class UIUtils {

    public static final Color PRIMARY        = new Color(41,  128, 185);
    public static final Color PRIMARY_DARK   = new Color(21,  90,  145);
    public static final Color ACCENT         = new Color(39,  174, 96);
    public static final Color DANGER         = new Color(192, 57,  43);
    public static final Color WARNING        = new Color(243, 156, 18);
    public static final Color BG_PANEL       = new Color(236, 240, 241);
    public static final Color BG_CARD        = Color.WHITE;
    public static final Color TEXT_PRIMARY   = new Color(44,  62,  80);
    public static final Color TEXT_SECONDARY = new Color(127, 140, 141);
    public static final Color SIDEBAR_BG     = new Color(44,  62,  80);
    public static final Color SIDEBAR_TEXT   = new Color(189, 195, 199);
    public static final Color SIDEBAR_HOVER  = new Color(52,  73,  94);

    public static final Font FONT_TITLE    = new Font("Segoe UI", Font.BOLD,  22);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.BOLD,  15);
    public static final Font FONT_BODY     = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_SMALL    = new Font("Segoe UI", Font.PLAIN, 11);
    public static final Font FONT_LABEL    = new Font("Segoe UI", Font.BOLD,  13);
    public static final Font FONT_BUTTON   = new Font("Segoe UI", Font.BOLD,  13);

    public static final int CARD_PADDING = 20;
    public static final int BORDER_RADIUS = 10;

    private UIUtils() {}

    /** Solid coloured button with rounded corners. */
    public static JButton createButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isPressed()  ? bg.darker()   :
                            getModel().isRollover() ? bg.brighter() : bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), BORDER_RADIUS, BORDER_RADIUS);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setFont(FONT_BUTTON);
        btn.setForeground(fg);
        btn.setBackground(bg);
        btn.setOpaque(false);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(new EmptyBorder(8, 20, 8, 20));
        return btn;
    }

    public static JButton primaryButton(String text)  { return createButton(text, PRIMARY,  Color.WHITE); }
    public static JButton successButton(String text)  { return createButton(text, ACCENT,   Color.WHITE); }
    public static JButton dangerButton(String text)   { return createButton(text, DANGER,   Color.WHITE); }
    public static JButton warningButton(String text)  { return createButton(text, WARNING,  Color.WHITE); }

    /** Rounded white card panel. */
    public static JPanel createCard(int padding) {
        JPanel card = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(BG_CARD);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), BORDER_RADIUS*2, BORDER_RADIUS*2);
                g2.setColor(new Color(220,220,220));
                g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, BORDER_RADIUS*2, BORDER_RADIUS*2);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(padding, padding, padding, padding));
        return card;
    }

    /** Gradient header banner. */
    public static JPanel createHeaderPanel(String title, Color from, Color to) {
        JPanel header = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new GradientPaint(0, 0, from, getWidth(), 0, to));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        JLabel lbl = new JLabel(title);
        lbl.setFont(FONT_TITLE);
        lbl.setForeground(Color.WHITE);
        lbl.setBorder(new EmptyBorder(18, 24, 18, 24));
        header.add(lbl, BorderLayout.CENTER);
        header.setOpaque(false);
        return header;
    }

    public static JLabel fieldLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_LABEL);
        l.setForeground(TEXT_SECONDARY);
        return l;
    }

    public static JLabel valueLabel(String text) {
        JLabel l = new JLabel(text != null ? text : "—");
        l.setFont(FONT_BODY);
        l.setForeground(TEXT_PRIMARY);
        return l;
    }

    public static JTextField styledField(int cols) {
        JTextField tf = new JTextField(cols);
        tf.setFont(FONT_BODY);
        tf.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(200,200,200), 1, true),
                new EmptyBorder(6, 10, 6, 10)));
        return tf;
    }

    public static JComboBox<String> styledCombo(String[] items) {
        JComboBox<String> cb = new JComboBox<>(items);
        cb.setFont(FONT_BODY);
        cb.setBackground(Color.WHITE);
        return cb;
    }

    public static JSeparator hSeparator() {
        JSeparator s = new JSeparator();
        s.setForeground(new Color(220, 220, 220));
        return s;
    }

    /** Circular crop of an image icon. */
    public static ImageIcon circularIcon(ImageIcon source, int size) {
        if (source == null) return defaultAvatarIcon(size);
        Image scaled = source.getImage().getScaledInstance(size, size, Image.SCALE_SMOOTH);
        BufferedImage bi = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = bi.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setClip(new Ellipse2D.Float(0, 0, size, size));
        g2.drawImage(scaled, 0, 0, null);
        g2.dispose();
        return new ImageIcon(bi);
    }

    /** Placeholder avatar with initial letter. */
    public static ImageIcon initialAvatarIcon(String name, int size) {
        BufferedImage bi = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = bi.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int hash = name != null ? Math.abs(name.hashCode()) : 0;
        Color[] palette = {PRIMARY, ACCENT, new Color(155,89,182), new Color(230,126,34)};
        g2.setColor(palette[hash % palette.length]);
        g2.fillOval(0, 0, size, size);
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Segoe UI", Font.BOLD, size/2));
        String letter = (name != null && !name.isEmpty()) ? name.substring(0,1).toUpperCase() : "?";
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(letter, (size - fm.stringWidth(letter))/2, (size - fm.getHeight())/2 + fm.getAscent());
        g2.dispose();
        return new ImageIcon(bi);
    }

    public static ImageIcon defaultAvatarIcon(int size) { return initialAvatarIcon("?", size); }
}
