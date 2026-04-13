package com.college.frs.view;

import com.college.frs.utils.FileUtils;
import com.college.frs.utils.UIUtils;
//import org.opencv.core.Mat;

import javax.swing.*;
import java.awt.*;

/**
 * Panel that displays the live webcam feed with face-detection overlays.
 */
public class CameraPanel extends JPanel {

    private ImageIcon currentFrame;
    private String    statusText  = "Camera not started";
    private Color     statusColor = UIUtils.TEXT_SECONDARY;
    private static final int STATUS_BAR_H = 30;

    public CameraPanel() {
        setBackground(new Color(20, 20, 20));
        setMinimumSize(new Dimension(480, 380));
        setPreferredSize(new Dimension(640, 480));
    }

    /** Called from the camera loop; converts Mat -> ImageIcon and repaints. */
    public void updateFrame(java.awt.image.BufferedImage image) {
        if (image == null) return;

        currentFrame = new ImageIcon(image);
        repaint();
    }

    public void setStatus(String text, Color color) {
        this.statusText = text; this.statusColor = color; repaint();
    }

    public void clearFrame() { currentFrame = null; repaint(); }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        int w = getWidth();
        int h = getHeight() - STATUS_BAR_H;

        if (currentFrame != null) {
            int iw = currentFrame.getIconWidth(), ih = currentFrame.getIconHeight();
            double scale = Math.min((double) w / iw, (double) h / ih);
            int dw = (int)(iw*scale), dh = (int)(ih*scale);
            g2.drawImage(currentFrame.getImage(), (w-dw)/2, (h-dh)/2, dw, dh, null);
        } else {
            g2.setColor(new Color(30,30,30));
            g2.fillRect(0, 0, w, h);
            g2.setColor(new Color(80,80,80));
            g2.setFont(new Font("Segoe UI", Font.PLAIN, 16));
            String msg = "Camera feed will appear here";
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(msg, (w - fm.stringWidth(msg))/2, h/2);
        }

        // Status bar
        g2.setColor(new Color(20,20,20,200));
        g2.fillRect(0, h, w, STATUS_BAR_H);
        g2.setColor(statusColor);
        g2.fillOval(10, h+9, 10, 10);
        g2.setFont(UIUtils.FONT_SMALL);
        g2.setColor(Color.WHITE);
        g2.drawString(statusText, 28, h+20);
        g2.setColor(new Color(60,60,60));
        g2.drawRect(0, 0, w-1, getHeight()-1);
    }
}
