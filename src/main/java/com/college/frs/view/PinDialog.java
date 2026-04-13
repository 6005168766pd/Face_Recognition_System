package com.college.frs.view;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;

/**
 * PinDialog — v7.0 (Lockout Edition)
 *
 * Changes over v6.1:
 *
 *   ATTEMPT COUNTER (Part 2.2)
 *     - Shows "Attempt N / 3" below the PIN field.
 *     - After 3 wrong PINs the AppController triggers the 30-second lockout
 *       (lock logic lives in AppController so the DAO/session state stays there).
 *     - showError() now accepts an optional String so the caller can pass
 *       "Wrong PIN.  2 attempt(s) remaining." — the dialog displays it and shakes.
 *
 *   SHAKE ANIMATION  (unchanged from v6.1 — still fires on every wrong PIN)
 *
 *   CALLBACKS  (unchanged API — onPinConfirmed / onCancelled)
 *
 *   KEYBOARD SUPPORT  (unchanged — Enter confirms, Escape cancels)
 *
 *   LAYOUT  (unchanged)
 */
public class PinDialog extends JDialog {

    // ── Shake animation ───────────────────────────────────────────────────────
    private static final int SHAKE_AMPLITUDE = 8;
    private static final int SHAKE_CYCLES    = 4;
    private static final int SHAKE_DELAY_MS  = 30;

    // ── State ─────────────────────────────────────────────────────────────────
    private final JPasswordField pinField;
    private final JLabel         errorLabel;
    private final JLabel         attemptLabel;
    private final JButton[]      numKeys = new JButton[10];
    private JButton        backBtn;
    private JButton        okBtn;

    private Runnable          onCancelledCallback;
    private PinConfirmedCallback onPinConfirmedCallback;

    // ══════════════════════════════════════════════════════════════════════════
    //  CALLBACK INTERFACES
    // ══════════════════════════════════════════════════════════════════════════

    public interface PinConfirmedCallback {
        void onConfirmed(String pin);
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  CONSTRUCTOR
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * @param owner      parent frame
     * @param userName   display name of the recognized user (shown in title)
     * @param confidence confidence percentage (shown in subtitle)
     */
    public PinDialog(Frame owner, String userName, int confidence) {
        super(owner, "PIN Verification", true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        JPanel root = new JPanel(new BorderLayout(0, 0));
        root.setBackground(new Color(30, 30, 40));
        root.setBorder(new EmptyBorder(20, 24, 20, 24));
        setContentPane(root);

        // ── Header ────────────────────────────────────────────────────────────
        JPanel header = new JPanel(new GridLayout(2, 1, 0, 4));
        header.setOpaque(false);

        JLabel nameLabel = new JLabel("Welcome, " + userName, SwingConstants.CENTER);
        nameLabel.setForeground(Color.WHITE);
        nameLabel.setFont(nameLabel.getFont().deriveFont(Font.BOLD, 16f));

        JLabel confLabel = new JLabel(
                "Confidence: " + confidence + "% — please confirm your PIN",
                SwingConstants.CENTER);
        confLabel.setForeground(new Color(160, 160, 160));
        confLabel.setFont(confLabel.getFont().deriveFont(12f));

        header.add(nameLabel);
        header.add(confLabel);
        root.add(header, BorderLayout.NORTH);

        // ── Centre: PIN field + error + attempt counter ───────────────────────
        JPanel centre = new JPanel(new GridLayout(3, 1, 0, 6));
        centre.setOpaque(false);
        centre.setBorder(new EmptyBorder(16, 0, 8, 0));

        pinField = new JPasswordField(4);
        pinField.setHorizontalAlignment(SwingConstants.CENTER);
        pinField.setFont(pinField.getFont().deriveFont(Font.BOLD, 28f));
        pinField.setBackground(new Color(50, 50, 65));
        pinField.setForeground(Color.WHITE);
        pinField.setCaretColor(Color.WHITE);
        pinField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(80, 80, 110), 1),
                new EmptyBorder(6, 10, 6, 10)));
        pinField.setEchoChar('●');
        centre.add(pinField);

        errorLabel = new JLabel(" ", SwingConstants.CENTER);
        errorLabel.setForeground(new Color(220, 80, 80));
        errorLabel.setFont(errorLabel.getFont().deriveFont(Font.BOLD, 12f));
        centre.add(errorLabel);

        attemptLabel = new JLabel(" ", SwingConstants.CENTER);
        attemptLabel.setForeground(new Color(140, 140, 140));
        attemptLabel.setFont(attemptLabel.getFont().deriveFont(11f));
        centre.add(attemptLabel);

        root.add(centre, BorderLayout.CENTER);

        // ── Numpad ─────────────────────────────────────────────────────────────
        JPanel pad = buildNumpad();
        root.add(pad, BorderLayout.SOUTH);

        // ── Keyboard support ──────────────────────────────────────────────────
        pinField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER)  confirm();
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) cancel();
            }
        });

        // ── Window close = cancel ─────────────────────────────────────────────
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { cancel(); }
        });

        pack();
        setLocationRelativeTo(owner);
        pinField.requestFocusInWindow();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  NUMPAD
    // ══════════════════════════════════════════════════════════════════════════

    private JPanel buildNumpad() {
        JPanel pad = new JPanel(new GridLayout(4, 3, 6, 6));
        pad.setOpaque(false);
        pad.setBorder(new EmptyBorder(8, 0, 0, 0));

        // 1–9
        for (int d = 1; d <= 9; d++) {
            numKeys[d] = makeNumKey(String.valueOf(d));
            final String digit = String.valueOf(d);
            numKeys[d].addActionListener(e -> appendDigit(digit));
            pad.add(numKeys[d]);
        }

        // Bottom row: Back | 0 | OK
        backBtn = makeFuncKey("⌫");
        backBtn.addActionListener(e -> backspace());
        pad.add(backBtn);

        numKeys[0] = makeNumKey("0");
        numKeys[0].addActionListener(e -> appendDigit("0"));
        pad.add(numKeys[0]);

        okBtn = makeFuncKey("OK");
        okBtn.setForeground(new Color(80, 200, 80));
        okBtn.addActionListener(e -> confirm());
        pad.add(okBtn);

        return pad;
    }

    private JButton makeNumKey(String label) {
        JButton b = new JButton(label);
        b.setFont(b.getFont().deriveFont(Font.BOLD, 18f));
        b.setForeground(Color.WHITE);
        b.setBackground(new Color(55, 55, 75));
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(80, 80, 110), 1),
                new EmptyBorder(10, 0, 10, 0)));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    private JButton makeFuncKey(String label) {
        JButton b = makeNumKey(label);
        b.setBackground(new Color(70, 70, 95));
        return b;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  PIN INPUT HELPERS
    // ══════════════════════════════════════════════════════════════════════════

    private void appendDigit(String digit) {
        String cur = new String(pinField.getPassword());
        if (cur.length() < 4) {
            pinField.setText(cur + digit);
        }
    }

    private void backspace() {
        String cur = new String(pinField.getPassword());
        if (!cur.isEmpty()) pinField.setText(cur.substring(0, cur.length() - 1));
    }

    private void confirm() {
        String pin = new String(pinField.getPassword());
        if (pin.length() < 4) {
            showError("Please enter a 4-digit PIN.");
            return;
        }
        if (onPinConfirmedCallback != null) {
            onPinConfirmedCallback.onConfirmed(pin);
        }
    }

    private void cancel() {
        if (onCancelledCallback != null) onCancelledCallback.run();
        dispose();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  PUBLIC API
    // ══════════════════════════════════════════════════════════════════════════

    /** Register the callback that fires when the user confirms their PIN. */
    public void setOnPinConfirmed(PinConfirmedCallback callback) {
        this.onPinConfirmedCallback = callback;
    }

    /** Register the callback that fires when the user cancels. */
    public void setOnCancelled(Runnable callback) {
        this.onCancelledCallback = callback;
    }

    /**
     * Displays an error message, clears the PIN field, and shakes the dialog.
     *
     * @param message Error text to show (e.g. "Wrong PIN. 2 attempt(s) remaining.")
     */
    public void showError(String message) {
        errorLabel.setText(message);
        pinField.setText("");
        pinField.requestFocusInWindow();
        shake();
    }

    /**
     * Updates the attempt counter label.
     *
     * @param current  failures so far (1-based)
     * @param maximum  maximum allowed failures (e.g. 3)
     */
    public void updateAttemptCounter(int current, int maximum) {
        if (current <= 0) {
            attemptLabel.setText(" ");
        } else {
            attemptLabel.setText("Attempt " + current + " / " + maximum);
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  SHAKE ANIMATION
    // ══════════════════════════════════════════════════════════════════════════

    private void shake() {
        Point origin = getLocation();
        Timer shakeTimer = new Timer(SHAKE_DELAY_MS, null);
        final int[] step = {0};
        shakeTimer.addActionListener(e -> {
            int totalSteps = SHAKE_CYCLES * 4;
            if (step[0] >= totalSteps) {
                setLocation(origin);
                shakeTimer.stop();
                return;
            }
            int phase = step[0] % 4;
            int dx = switch (phase) {
                case 0 ->  SHAKE_AMPLITUDE;
                case 1 -> -SHAKE_AMPLITUDE;
                case 2 -> -SHAKE_AMPLITUDE;
                default -> SHAKE_AMPLITUDE;
            };
            setLocation(origin.x + dx, origin.y);
            step[0]++;
        });
        shakeTimer.start();
    }
}