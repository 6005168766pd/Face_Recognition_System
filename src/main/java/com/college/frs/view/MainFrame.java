package com.college.frs.view;

import com.college.frs.controller.AppController;
import com.college.frs.model.AttendanceRecord;
import com.college.frs.model.User;
import com.college.frs.model.UserDetails;
import com.college.frs.model.UserProfile;
import com.college.frs.utils.UIUtils;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Root application window — v4.1
 *
 * Cards (all via CardLayout, no sidebar):
 *   CARD_LOGIN   → LoginPanel        (camera-only landing)
 *   CARD_ADMIN   → AdminDashboard    (Admin)
 *   CARD_HOD     → HODDashboard      (HOD)
 *   CARD_FACULTY → FacultyDashboard  (Faculty)  ← NEW
 *   CARD_USER    → DashboardPanel    (Student)
 *
 * No dashboard is accessible without first passing face recognition on LoginPanel.
 */
public class MainFrame extends JFrame {

    private static final String CARD_LOGIN   = "Login";
    private static final String CARD_ADMIN   = "Admin";
    private static final String CARD_HOD     = "HOD";
    private static final String CARD_FACULTY = "Faculty";
    private static final String CARD_USER    = "User";

    private AppController controller;

    private final CardLayout cards      = new CardLayout();
    private final JPanel     cardHolder = new JPanel(cards);

    // Permanent panels
    private final LoginPanel     loginPanel;
    private DashboardPanel dashboardPanel;

    // Role-specific panels (rebuilt fresh on each login)
    private AdminDashboard   adminDashboard;
    private HODDashboard     hodDashboard;
    private FacultyDashboard facultyDashboard;

    public MainFrame(AppController controller) {
        this.controller = controller;
        //controller.setMainFrame(this);

        setTitle("Face Recognition System");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1280, 780);
        setMinimumSize(new Dimension(900, 620));
        setLocationRelativeTo(null);

        loginPanel     = new LoginPanel();
        dashboardPanel = null; // ✅

        buildUI();
//        wireButtons();
        setupWindowListener();
        setupKeyboardShortcut();
    }

    // ── Public navigation API ─────────────────────────────────

    public LoginPanel  getLoginPanel()  { return loginPanel;  }
//    public CameraPanel getCameraPanel() { return loginPanel.getCameraPanel(); }

    public void showLoginPanel() {
        cards.show(cardHolder, CARD_LOGIN);
    }
    public void setController(AppController controller) {
        this.controller = controller;
    }
    public void showAdminDashboard(User user, UserDetails details) {

        if (adminDashboard != null) cardHolder.remove(adminDashboard);

        // ✅ Convert to UserProfile
        UserProfile profile = UserProfile.from(user, details);

        // ✅ Use new constructor
        adminDashboard = new AdminDashboard(
                profile,
                controller.getUserService(),
                controller.getAttendanceService(),
                controller.getFaceService(),
                controller,
                () -> controller.logout()
        );

        cardHolder.add(adminDashboard, CARD_ADMIN);
        cards.show(cardHolder, CARD_ADMIN);
    }

    public void showHODDashboard(User user, UserDetails details) {

        if (hodDashboard != null) cardHolder.remove(hodDashboard);

        // ✅ Convert to UserProfile
        UserProfile profile = UserProfile.from(user, details);

        // ✅ Use correct constructor
        hodDashboard = new HODDashboard(
                profile,
                controller.getUserService(),
                controller.getAttendanceService(),
                controller,
                () -> controller.logout()
        );

        cardHolder.add(hodDashboard, CARD_HOD);
        cards.show(cardHolder, CARD_HOD);
    }
//    private void setupKeyboardShortcut() {
//        javax.swing.InputMap inputMap = this.getRootPane()
//                .getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
//
//        javax.swing.ActionMap actionMap = this.getRootPane().getActionMap();
//
//        inputMap.put(javax.swing.KeyStroke.getKeyStroke("F1"), "OPEN_PIN");
//
////        actionMap.put("OPEN_PIN", new javax.swing.AbstractAction() {
////            @Override
////            public void actionPerformed(java.awt.event.ActionEvent e) {
////                System.out.println("F1 pressed → Opening PIN dialog");
//
//                inputMap.put(KeyStroke.getKeyStroke("F1"), "OPEN_ADMIN");
////
////                actionMap.put("OPEN_ADMIN", new AbstractAction() {
////                    @Override
////                    public void actionPerformed(ActionEvent e) {
////
////                        System.out.println("F1 pressed → Direct Admin Login");
////                        // stop camera first
////                        if (controller != null) {
////                            controller.stopCamera();
////                        }
////                        // 🔥 Create dummy admin user
////
////                        User admin = new User();
////                        admin.setId(1);
////                        admin.setName("Admin");
////                        admin.setRole("Admin");
////
////                        UserDetails details = new UserDetails(); // empty is fine
////
////                        // 🔥 DIRECTLY open dashboard (bypass controller)
////                        showAdminDashboard(admin, details);
////                    }
////                });
////            }
////        });
//        actionMap.put("OPEN_ADMIN", new AbstractAction() {
//            @Override
//            public void actionPerformed(ActionEvent e) {
//
//                String name = JOptionPane.showInputDialog("Enter Username:");
//                String pin  = JOptionPane.showInputDialog("Enter PIN:");
//
//                if (name == null || pin == null) return;
//
//                User user = controller.getUserService().getUserByNameAndPin(name, pin);
//
//                if (user != null) {
//                    controller.stopCamera();
//                    controller.loginAs(user);
//                } else {
//                    JOptionPane.showMessageDialog(null, "Invalid credentials");
//                }
//            }
//        });
//    }
private void setupKeyboardShortcut() {

    InputMap inputMap = this.getRootPane()
            .getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);

    ActionMap actionMap = this.getRootPane().getActionMap();

    // 🔥 Single mapping only
    inputMap.put(KeyStroke.getKeyStroke("F1"), "OPEN_ADMIN");

    actionMap.put("OPEN_ADMIN", new AbstractAction() {
        @Override
        public void actionPerformed(ActionEvent e) {

            System.out.println("F1 pressed → Login via Name + PIN");

            String name = JOptionPane.showInputDialog(null, "Enter Username:");
            if (name == null || name.trim().isEmpty()) return;

            String pin = JOptionPane.showInputDialog(null, "Enter PIN:");
            if (pin == null || pin.trim().isEmpty()) return;

            User user = controller.getUserService().getUserByNameAndPin(name.trim(), pin.trim());

            if (user != null) {

                System.out.println("Login success: " + user.getName());

                controller.stopCamera(); // 🔥 IMPORTANT
                controller.loginAs(user);

            } else {
                JOptionPane.showMessageDialog(null, "Invalid Username or PIN");
            }
        }
    });
}
    /** Called after Faculty is recognised. Builds a fresh FacultyDashboard. */
    public void showFacultyDashboard(User user, UserDetails details) {

        if (facultyDashboard != null) cardHolder.remove(facultyDashboard);

        // ✅ Convert to UserProfile
        UserProfile profile = UserProfile.from(user, details);

        // ✅ Correct constructor
        facultyDashboard = new FacultyDashboard(
                profile,
                controller.getUserService(),
                controller.getAttendanceService(),
                () -> controller.logout()
        );

        cardHolder.add(facultyDashboard, CARD_FACULTY);
        cards.show(cardHolder, CARD_FACULTY);
    }

    /** Called after Student is recognised. Populates the shared DashboardPanel. */
    public void showUserDashboard(User user, UserDetails details, AttendanceRecord rec) {

        // ✅ Remove old panel if exists
        if (dashboardPanel != null) {
            cardHolder.remove(dashboardPanel);
        }

        // ✅ Convert to UserProfile
        UserProfile profile = UserProfile.from(user, details);

        // ✅ Set dynamic data (important)
        if (rec != null) {
            profile.setAttendanceStatus(rec.getStatus());
            profile.setCheckIn(rec.getCheckIn()); // must be LocalDateTime
            profile.setConfidence(rec.getConfidence());
        }

        // ✅ Create new panel (new design)
        dashboardPanel = new DashboardPanel(
                profile,
                () -> controller.logout()
        );

        // ✅ Add and show
        cardHolder.add(dashboardPanel, CARD_USER);
        cards.show(cardHolder, CARD_USER);
    }

    // ── Build ─────────────────────────────────────────────────

    private void buildUI() {
        setLayout(new BorderLayout());
        cardHolder.add(loginPanel,     CARD_LOGIN);
//        cardHolder.add(dashboardPanel, CARD_USER);
        // Admin, HOD, Faculty panels added lazily on first login
        add(cardHolder, BorderLayout.CENTER);
        cards.show(cardHolder, CARD_LOGIN);
    }

//    private void wireButtons() {
//        dashboardPanel.addBackListener   (e -> controller.logout());
//        dashboardPanel.addLogoutListener (e -> controller.logout());
//    }

    private void setupWindowListener() {
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                int choice = JOptionPane.showConfirmDialog(
                        MainFrame.this, "Exit Face Recognition System?",
                        "Confirm Exit", JOptionPane.YES_NO_OPTION);
                if (choice == JOptionPane.YES_OPTION) {
                    controller.shutdown(); dispose(); System.exit(0);
                }
            }
        });
    }
}