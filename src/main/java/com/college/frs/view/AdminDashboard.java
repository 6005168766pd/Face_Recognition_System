package com.college.frs.view;

import com.college.frs.controller.AppController;
import com.college.frs.model.AttendanceRecord;
import com.college.frs.model.User;
import com.college.frs.model.UserProfile;
import com.college.frs.service.AttendanceService;
import com.college.frs.service.FaceRecognitionService;
import com.college.frs.service.UserService;
import com.college.frs.utils.ExportUtils;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Ellipse2D;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Admin Dashboard — v5.1
 * Tabs: Overview (Profile + System Stats + Dept summary) | Users | Attendance
 */
public class AdminDashboard extends JPanel {

    // ── Palette ──────────────────────────────────────────────────────────────
    private static final Color BG_DARK     = new Color(0x13111C);
    private static final Color BG_CARD     = new Color(0x1E1B2E);
    private static final Color BG_CARD_ALT = new Color(0x272342);
    private static final Color ACCENT      = new Color(0xA855F7);   // violet
    private static final Color ACCENT_BLUE = new Color(0x3B82F6);
    private static final Color ACCENT_GRN  = new Color(0x22C55E);
    private static final Color ACCENT_AMB  = new Color(0xF59E0B);
    private static final Color ACCENT_PNK  = new Color(0xEC4899);
    private static final Color ACCENT_CYAN = new Color(0x06B6D4);
    private static final Color TEXT_PRI    = new Color(0xF1EEFF);
    private static final Color TEXT_SEC    = new Color(0x8B83A8);
    private static final Color DIVIDER     = new Color(0x332D50);

    private final UserProfile            adminProfile;
    private final UserService            userService;
    private final AttendanceService      attendanceService;
    private final FaceRecognitionService faceService;
    private final Runnable               onLogout;

    // ── User management state ─────────────────────────────────────────────────
    private DefaultTableModel userModel;
    private JTable            userTable;
    private JTextField        searchField;
    private AppController controller;
    // ── Attendance state ──────────────────────────────────────────────────────
    private DefaultTableModel attendanceModel;
    private JTable            attendanceTable;

    public AdminDashboard(UserProfile adminProfile,
                          UserService userService,
                          AttendanceService attendanceService,
                          FaceRecognitionService faceService,
                          AppController controller,
                          Runnable onLogout) {
        this.adminProfile     = adminProfile;
        this.userService      = userService;
        this.attendanceService = attendanceService;
        this.faceService      = faceService;
        this.onLogout         = onLogout;
        this.controller = controller;
        setBackground(BG_DARK);
        setLayout(new BorderLayout());
        buildUI();

    }

    // ════════════════════════════════════════════════════════════════════════
    //  BUILD UI
    // ════════════════════════════════════════════════════════════════════════
    private void buildUI() {
        add(buildTopBar(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP);
        tabs.setBackground(BG_DARK);
        tabs.setForeground(TEXT_PRI);
        tabs.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        tabs.addTab("📊  Overview",    buildOverviewTab());
        tabs.addTab("👥  Users",       buildUsersTab());
        tabs.addTab("📋  Attendance",  buildAttendanceTab());

        add(tabs, BorderLayout.CENTER);
    }

    // ── Top Bar ──────────────────────────────────────────────────────────────
    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(new Color(0x0E0C18));
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, DIVIDER),
                BorderFactory.createEmptyBorder(12, 24, 12, 24)
        ));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        JLabel app = new JLabel("FRS");
        app.setFont(new Font("Segoe UI", Font.BOLD, 14)); app.setForeground(ACCENT);
        JLabel sub = new JLabel("  /  Admin Panel");
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 13)); sub.setForeground(TEXT_SEC);
        left.add(app); left.add(sub);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        right.setOpaque(false);
        JLabel greet = new JLabel("Admin: " + adminProfile.getName());
        greet.setFont(new Font("Segoe UI", Font.PLAIN, 13)); greet.setForeground(TEXT_PRI);
        JButton logout = buildPillButton("⏻  Logout", new Color(0x7B1818), new Color(0xBB2222));
        logout.addActionListener(e -> { if (onLogout != null) onLogout.run(); });
        right.add(greet); right.add(logout);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  TAB 1: Overview  (Profile card + System stats + Dept summary)
    // ════════════════════════════════════════════════════════════════════════
    private JScrollPane buildOverviewTab() {
        JPanel content = new JPanel();
        content.setBackground(BG_DARK);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(24, 28, 28, 28));

        // Row 1: Admin profile card + System overview card
        JPanel row1 = new JPanel(new GridLayout(1, 2, 18, 0));
        row1.setOpaque(false); row1.setAlignmentX(LEFT_ALIGNMENT);
        row1.add(buildAdminProfileCard());
        row1.add(buildSystemOverviewCard());
        content.add(row1);
        content.add(Box.createVerticalStrut(18));

        // Row 2: Department summary table (full width)
        JPanel deptCard = buildDeptSummaryCard();
        deptCard.setAlignmentX(LEFT_ALIGNMENT);
        content.add(deptCard);

        JScrollPane sp = new JScrollPane(content);
        sp.setBorder(null);
        sp.getViewport().setBackground(BG_DARK);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    // ── Admin Profile Card ───────────────────────────────────────────────────
    private JPanel buildAdminProfileCard() {
        JPanel card = createCard("🛡  Admin Profile");

        JPanel av = new JPanel(new FlowLayout(FlowLayout.CENTER));
        av.setOpaque(false);
        av.add(buildAvatar(adminProfile.getName(), 72, ACCENT));
        card.add(av);
        card.add(Box.createVerticalStrut(8));

        JLabel nameLabel = new JLabel(adminProfile.getName(), SwingConstants.CENTER);
        nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        nameLabel.setForeground(TEXT_PRI); nameLabel.setAlignmentX(CENTER_ALIGNMENT);
        card.add(nameLabel);
        card.add(Box.createVerticalStrut(4));

        JPanel badgeRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        badgeRow.setOpaque(false);
        badgeRow.add(buildBadge("ADMIN", ACCENT));
        badgeRow.add(buildBadge("FULL ACCESS", ACCENT_GRN));
        card.add(badgeRow);
        card.add(Box.createVerticalStrut(14));
        addDivider(card);
        card.add(Box.createVerticalStrut(10));

        addInfoRow(card, "👤  Name",         adminProfile.getName());
        addInfoRow(card, "🎭  Role",          "Administrator");
        addInfoRow(card, "🏛  Department",    safeOr(adminProfile.getDepartment(), "Administration"));
        addInfoRow(card, "📧  Email",         safeOr(adminProfile.getEmail(), "admin@college.edu"));
        addInfoRow(card, "📱  Phone",         safeOr(adminProfile.getPhone(), "N/A"));
        addInfoRow(card, "🪪  Employee ID",   safeOr(adminProfile.getEmployeeId(), "ADMIN001"));

        return card;
    }

    // ── System Overview Card ──────────────────────────────────────────────────
    private JPanel buildSystemOverviewCard() {
        JPanel card = createCard("⚙  System Overview");

        List<User> allUsers = userService.getAllUsers();
        long totalStudents = allUsers.stream().filter(u -> "Student".equalsIgnoreCase(u.getRole())).count();
        long totalFaculty  = allUsers.stream().filter(u -> "Faculty".equalsIgnoreCase(u.getRole())).count();
        long totalHODs     = allUsers.stream().filter(u -> "HOD".equalsIgnoreCase(u.getRole())).count();
        long totalAdmins   = allUsers.stream().filter(u -> "Admin".equalsIgnoreCase(u.getRole())).count();

        long presentToday = attendanceService
                .getAttendanceByDateRange(LocalDate.now(), LocalDate.now())
                .stream().filter(r -> !"Absent".equalsIgnoreCase(r.getStatus())).count();

        // 2×3 stat grid
        JPanel grid = new JPanel(new GridLayout(2, 3, 12, 12));
        grid.setOpaque(false);
        grid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 160));
        grid.setAlignmentX(LEFT_ALIGNMENT);
        grid.add(buildStatBox(String.valueOf(allUsers.size()), "Total Users",    ACCENT));
        grid.add(buildStatBox(String.valueOf(totalStudents),   "Students",       ACCENT_BLUE));
        grid.add(buildStatBox(String.valueOf(totalFaculty),    "Faculty",        ACCENT_CYAN));
        grid.add(buildStatBox(String.valueOf(totalHODs),       "HODs",           ACCENT_AMB));
        grid.add(buildStatBox(String.valueOf(totalAdmins),     "Admins",         ACCENT_PNK));
        grid.add(buildStatBox(String.valueOf(presentToday),    "Present Today",  ACCENT_GRN));
        card.add(grid);

        card.add(Box.createVerticalStrut(14));
        addDivider(card);
        card.add(Box.createVerticalStrut(10));

        // Model status
        boolean modelExists = controller.getInsightFaceClient().isServiceHealthy();
        JPanel modelRow = new JPanel(new BorderLayout(8, 0));
        modelRow.setOpaque(false);
        modelRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        JLabel modelLbl = new JLabel("🧠  Recognition Model");
        modelLbl.setFont(new Font("Segoe UI", Font.PLAIN, 12)); modelLbl.setForeground(TEXT_SEC);
        JLabel modelVal = new JLabel(modelExists ? "✅ Trained" : "⚠ Not Trained");
        modelVal.setFont(new Font("Segoe UI", Font.BOLD, 12));
        modelVal.setForeground(modelExists ? ACCENT_GRN : ACCENT_AMB);
        modelRow.add(modelLbl, BorderLayout.WEST); modelRow.add(modelVal, BorderLayout.CENTER);
        card.add(modelRow);

        return card;
    }

    // ── Department Summary Table ──────────────────────────────────────────────
    private JPanel buildDeptSummaryCard() {
        JPanel card = createCard("🏛  Department Summary — Present Today");

        List<User> allUsers = userService.getAllUsers();
        List<AttendanceRecord> todayRecords = attendanceService
                .getAttendanceByDateRange(LocalDate.now(), LocalDate.now());

        Map<String, Long> deptUserCount = allUsers.stream()
                .filter(u -> "Student".equalsIgnoreCase(u.getRole()))
                .collect(Collectors.groupingBy(
                        u -> safeOr(u.getDepartment(), "Unknown"), Collectors.counting()));

        Map<String, Long> deptPresentCount = todayRecords.stream()
                .filter(r -> !"Absent".equalsIgnoreCase(r.getStatus()))
                .collect(Collectors.groupingBy(
                        r -> safeOr(r.getDepartment(), "Unknown"), Collectors.counting()));

        String[] cols = {"Department", "Total Students", "Present Today", "Attendance %"};
        Object[][] data = new Object[deptUserCount.size()][4];
        int i = 0;
        for (Map.Entry<String, Long> e : deptUserCount.entrySet()) {
            String dept = e.getKey();
            long total  = e.getValue();
            long present = deptPresentCount.getOrDefault(dept, 0L);
            double pct  = total > 0 ? (present * 100.0 / total) : 0;
            data[i++] = new Object[]{dept, total, present, String.format("%.1f%%", pct)};
        }

        JTable table = buildStyledTable(data, cols);
        table.setDefaultRenderer(Object.class, new AttendancePctRenderer());
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createLineBorder(DIVIDER));
        sp.getViewport().setBackground(BG_CARD_ALT);
        sp.setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));
        sp.setAlignmentX(LEFT_ALIGNMENT);
        card.add(sp);

        return card;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  TAB 2: Users  (full CRUD + Train Model — existing functionality preserved)
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildUsersTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setBackground(BG_DARK);
        panel.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));

        // ── Toolbar ───────────────────────────────────────────────────────
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toolbar.setOpaque(false);

        searchField = buildTextField("Search name, email, role…", 20);
        JComboBox<String> roleFilter = new JComboBox<>(
                new String[]{"All Roles", "Admin", "HOD", "Faculty", "Student"});
        styleCombo(roleFilter);

        JButton addBtn   = buildPillButton("＋ Add User",   new Color(0x1A4A2A), new Color(0x226633));
        JButton editBtn  = buildPillButton("✎ Edit",        new Color(0x1A3A5A), new Color(0x2255AA));
        JButton delBtn   = buildPillButton("✕ Delete",      new Color(0x6A1818), new Color(0xAA2222));
        JButton trainBtn = buildPillButton("⚙ Train Model", new Color(0x4A2A00), new Color(0x886633));

        toolbar.add(searchField);
        toolbar.add(roleFilter);
        toolbar.add(addBtn); toolbar.add(editBtn); toolbar.add(delBtn);
        toolbar.add(Box.createHorizontalStrut(16));
        toolbar.add(trainBtn);

        // ── Table ─────────────────────────────────────────────────────────
        String[] cols = {"ID", "Name", "Role", "Department", "Email", "Phone", "Employee ID"};
        userModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        userTable = new JTable(userModel);
        styleTable(userTable);
        userTable.setDefaultRenderer(Object.class, new RoleColorRenderer());

        JScrollPane tableSP = new JScrollPane(userTable);
        tableSP.setBorder(new RoundedBorder(DIVIDER, 1, 8));
        tableSP.getViewport().setBackground(BG_CARD);

        // ── Status bar ────────────────────────────────────────────────────
        JLabel statusLbl = new JLabel("Loading users…");
        statusLbl.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        statusLbl.setForeground(TEXT_SEC);

        // ── Wire actions ──────────────────────────────────────────────────
        addBtn.addActionListener(e -> {
//            AddEditUserDialog dlg = new AddEditUserDialog(
//                    (JFrame) SwingUtilities.getWindowAncestor(this),
//                    null, userService, faceService, null, false);
            AddEditUserDialog dlg = new AddEditUserDialog(
                    (JFrame) SwingUtilities.getWindowAncestor(this),
                    controller
            );
            dlg.setVisible(true);
            loadUsers(null, "All Roles", statusLbl);
        });
        editBtn.addActionListener(e -> {
            int row = userTable.getSelectedRow();
            if (row < 0) { JOptionPane.showMessageDialog(this, "Select a user."); return; }
            int uid = (int) userTable.getValueAt(row, 0);
            AddEditUserDialog dlg = new AddEditUserDialog(
                    (JFrame) SwingUtilities.getWindowAncestor(this),
                    controller,
                    userService.getUserById(uid)
            );
            dlg.setVisible(true);
            loadUsers(null, "All Roles", statusLbl);
        });
        delBtn.addActionListener(e -> {
            int row = userTable.getSelectedRow();
            if (row < 0) { JOptionPane.showMessageDialog(this, "Select a user."); return; }
            int uid = (int) userTable.getValueAt(row, 0);
            if (JOptionPane.showConfirmDialog(this,
                    "Delete this user permanently?", "Confirm",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                userService.deleteUser(uid);
                loadUsers(null, "All Roles", statusLbl);
            }
        });
        trainBtn.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Train model with all registered faces?", "Train Model",
                    JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                JDialog progress = buildProgressDialog("Training model…");
                new Thread(() -> {
                    faceService.trainModel();
                    SwingUtilities.invokeLater(() -> {
                        progress.dispose();
                        JOptionPane.showMessageDialog(this,
                                "✅ Model trained successfully!", "Done",
                                JOptionPane.INFORMATION_MESSAGE);
                    });
                }, "train-thread").start();
                progress.setVisible(true);
            }
        });

        // Search + filter
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            void filter() { loadUsers(searchField.getText(), (String) roleFilter.getSelectedItem(), statusLbl); }
        });
        roleFilter.addActionListener(e ->
                loadUsers(searchField.getText(), (String) roleFilter.getSelectedItem(), statusLbl));

        panel.add(toolbar,   BorderLayout.NORTH);
        panel.add(tableSP,   BorderLayout.CENTER);
        panel.add(statusLbl, BorderLayout.SOUTH);

        SwingUtilities.invokeLater(() -> loadUsers(null, "All Roles", statusLbl));
        return panel;
    }

    private void loadUsers(String search, String role, JLabel statusLbl) {
        SwingWorker<List<User>, Void> worker = new SwingWorker<>() {

            @Override protected List<User> doInBackground() {
                return userService.getAllUsers();
            }

            @Override protected void done() {
                try {
                    userModel.setRowCount(0);

                    String s = (search != null && !search.equals("Search name, email, role…"))
                            ? search.toLowerCase()
                            : "";

                    List<User> users = get()
                            .stream()
                            .sorted((u1, u2) -> Integer.compare(u1.getId(), u2.getId()))
                            .toList();

                    int count = 0;

                    for (User u : users) {

                        if (!"All Roles".equals(role) && !role.equalsIgnoreCase(u.getRole()))
                            continue;

                        if (!s.isEmpty()
                                && !u.getName().toLowerCase().contains(s)
                                && (u.getEmail() == null || !u.getEmail().toLowerCase().contains(s))
                                && !u.getRole().toLowerCase().contains(s))
                            continue;

                        userModel.addRow(new Object[]{
                                u.getId(), u.getName(), u.getRole(),
                                safeOr(u.getDepartment(), "—"),
                                safeOr(u.getEmail(), "—"),
                                safeOr(u.getPhone(), "—"),
                                safeOr(u.getEmployeeId(), "—")
                        });

                        count++;
                    }

                    statusLbl.setText("Showing " + count + " users");

                    userModel.fireTableDataChanged();
                    userTable.revalidate();
                    userTable.repaint();

                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        };

        worker.execute();
    }

    // ════════════════════════════════════════════════════════════════════════
    //  TAB 3: Attendance
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildAttendanceTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setBackground(BG_DARK);
        panel.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        filterBar.setOpaque(false);
        JLabel fromLbl = new JLabel("From:"); fromLbl.setForeground(TEXT_SEC);
        JTextField fromField = buildDateField();
        JLabel toLbl = new JLabel("To:"); toLbl.setForeground(TEXT_SEC);
        JTextField toField = buildDateField();
        JComboBox<String> deptFilter = buildDeptCombo();

        JButton filterBtn = buildPillButton("🔍 Filter",  new Color(0x1A1A5A), new Color(0x2222AA));
        JButton pdfBtn    = buildPillButton("📄 PDF",     new Color(0x6A1818), new Color(0xAA2222));
        JButton excelBtn  = buildPillButton("📊 Excel",   new Color(0x1A4A28), new Color(0x226633));

        filterBar.add(fromLbl); filterBar.add(fromField);
        filterBar.add(toLbl);   filterBar.add(toField);
        filterBar.add(new JLabel("  Dept: ") {{setForeground(TEXT_SEC);}});
        filterBar.add(deptFilter);
        filterBar.add(filterBtn);
        filterBar.add(Box.createHorizontalStrut(10));
        filterBar.add(pdfBtn); filterBar.add(excelBtn);

        String[] cols = {"Name", "Role", "Department", "Date", "Check-In", "Status", "Confidence"};
        attendanceModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        attendanceTable = new JTable(attendanceModel);
        styleTable(attendanceTable);
        attendanceTable.setDefaultRenderer(Object.class, new StatusColorRenderer());

        JScrollPane tableSP = new JScrollPane(attendanceTable);
        tableSP.setBorder(new RoundedBorder(DIVIDER, 1, 8));
        tableSP.getViewport().setBackground(BG_CARD);

        JLabel statusLbl = new JLabel("All departments — today");
        statusLbl.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        statusLbl.setForeground(TEXT_SEC);

        filterBtn.addActionListener(e ->
                loadAttendance(fromField.getText(), toField.getText(),
                        (String) deptFilter.getSelectedItem(), statusLbl));
        pdfBtn.addActionListener(e   -> exportPDF());
        excelBtn.addActionListener(e -> exportExcel());

        panel.add(filterBar,  BorderLayout.NORTH);
        panel.add(tableSP,    BorderLayout.CENTER);
        panel.add(statusLbl,  BorderLayout.SOUTH);

        SwingUtilities.invokeLater(() -> loadAttendance(null, null, "All Departments", statusLbl));
        return panel;
    }

    private void loadAttendance(String from, String to, String dept, JLabel statusLbl) {
        SwingWorker<List<AttendanceRecord>, Void> w = new SwingWorker<>() {
            @Override protected List<AttendanceRecord> doInBackground() {
                LocalDate f = parseDate(from);
                LocalDate t = parseDate(to);
                if (f == null) f = LocalDate.now();
                if (t == null) t = LocalDate.now();
                if ("All Departments".equals(dept))
                    return attendanceService.getByDateRange(f, t);
                    return attendanceService.getByDateRangeAndDept(f, t, dept);
            }
            @Override protected void done() {
                try {
                    attendanceModel.setRowCount(0);
                    DateTimeFormatter fmt = DateTimeFormatter.ofPattern("hh:mm a");
                    for (AttendanceRecord r : get()) {
                        User u = userService.getUserById(r.getUserId());
                        String role = u != null ? u.getRole() : "—";
                        String ci   = r.getCheckIn() != null ? r.getCheckIn().format(fmt) : "—";
                        attendanceModel.addRow(new Object[]{
                                r.getUserName(), role, r.getDepartment(),
                                r.getDate(), ci, r.getStatus(),
                                String.format("%.1f%%", r.getConfidence())
                        });
                    }
                    statusLbl.setText("Loaded " + attendanceModel.getRowCount() + " records");
                } catch (Exception ex) { /* log */ }
            }
        };
        w.execute();
    }

    private void exportPDF() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("admin_attendance_" + LocalDate.now() + ".pdf"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION)
            ExportUtils.exportToPdf(attendanceTable, fc.getSelectedFile().getAbsolutePath(),
                    "College Attendance Report");
    }

    private void exportExcel() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("admin_attendance_" + LocalDate.now() + ".xlsx"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION)
            ExportUtils.exportToExcel(attendanceTable, fc.getSelectedFile().getAbsolutePath(),
                    "Attendance");
    }

    // ════════════════════════════════════════════════════════════════════════
    //  SHARED HELPERS
    // ════════════════════════════════════════════════════════════════════════
    private JPanel createCard(String title) {
        JPanel card = new JPanel();
        card.setBackground(BG_CARD);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createCompoundBorder(
                new RoundedBorder(DIVIDER, 1, 12),
                BorderFactory.createEmptyBorder(18, 20, 18, 20)
        ));
        JLabel h = new JLabel(title);
        h.setFont(new Font("Segoe UI", Font.BOLD, 14));
        h.setForeground(TEXT_PRI); h.setAlignmentX(LEFT_ALIGNMENT);
        card.add(h); card.add(Box.createVerticalStrut(12));
        addDivider(card); card.add(Box.createVerticalStrut(12));
        return card;
    }

    private void addInfoRow(JPanel p, String label, String value) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        row.setAlignmentX(LEFT_ALIGNMENT);
        JLabel lbl = new JLabel(label);
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 12)); lbl.setForeground(TEXT_SEC);
        lbl.setPreferredSize(new Dimension(150, 20));
        JLabel val = new JLabel(value != null ? value : "—");
        val.setFont(new Font("Segoe UI", Font.BOLD, 12)); val.setForeground(TEXT_PRI);
        row.add(lbl, BorderLayout.WEST); row.add(val, BorderLayout.CENTER);
        p.add(row); p.add(Box.createVerticalStrut(4));
    }

    private void addDivider(JPanel p) {
        JSeparator sep = new JSeparator();
        sep.setForeground(DIVIDER);
        sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        sep.setAlignmentX(LEFT_ALIGNMENT);
        p.add(sep);
    }

    private JPanel buildStatBox(String value, String label, Color accent) {
        JPanel box = new JPanel();
        box.setBackground(BG_CARD_ALT);
        box.setBorder(new RoundedBorder(accent.darker(), 1, 10));
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel v = new JLabel(value, SwingConstants.CENTER);
        v.setFont(new Font("Segoe UI", Font.BOLD, 22)); v.setForeground(accent);
        v.setAlignmentX(CENTER_ALIGNMENT);
        JLabel n = new JLabel(label, SwingConstants.CENTER);
        n.setFont(new Font("Segoe UI", Font.PLAIN, 10)); n.setForeground(TEXT_SEC);
        n.setAlignmentX(CENTER_ALIGNMENT);
        box.add(Box.createVerticalGlue());
        box.add(v); box.add(Box.createVerticalStrut(2)); box.add(n);
        box.add(Box.createVerticalGlue());
        return box;
    }

    private JPanel buildBadge(String text, Color color) {
        JPanel b = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 4));
        b.setBackground(color.darker().darker());
        b.setBorder(new RoundedBorder(color, 1, 10));
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 10)); lbl.setForeground(color);
        b.add(lbl);
        return b;
    }

    private JLabel buildAvatar(String name, int size, Color color) {
        return new JLabel() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color.darker());
                g2.fill(new Ellipse2D.Float(0, 0, size, size));
                g2.setColor(color); g2.setStroke(new BasicStroke(2f));
                g2.draw(new Ellipse2D.Float(1, 1, size - 2, size - 2));
                String init = name != null && !name.isEmpty()
                        ? String.valueOf(name.charAt(0)).toUpperCase() : "?";
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Segoe UI", Font.BOLD, size / 2));
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(init, (size - fm.stringWidth(init)) / 2,
                        (size - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
            { setPreferredSize(new Dimension(size, size)); setOpaque(false); }
        };
    }

    private JButton buildPillButton(String text, Color bg, Color hover) {
        JButton btn = new JButton(text) {
            boolean h = false;
            { addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { h = true;  repaint(); }
                public void mouseExited(MouseEvent e)  { h = false; repaint(); }
            }); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(h ? hover : bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                g2.setColor(Color.WHITE); g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(getText(),
                        (getWidth() - fm.stringWidth(getText())) / 2,
                        (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
        };
        btn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btn.setPreferredSize(new Dimension(120, 30));
        btn.setBorderPainted(false); btn.setContentAreaFilled(false); btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private JTable buildStyledTable(Object[][] data, String[] cols) {
        JTable t = new JTable(data, cols) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        styleTable(t);
        return t;
    }

    private void styleTable(JTable t) {
        t.setBackground(BG_CARD_ALT); t.setForeground(TEXT_PRI);
        t.setGridColor(DIVIDER);
        t.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        t.setRowHeight(26);
        t.getTableHeader().setBackground(new Color(0x100E1A));
        t.getTableHeader().setForeground(TEXT_SEC);
        t.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        t.setSelectionBackground(ACCENT.darker()); t.setSelectionForeground(Color.WHITE);
        t.setShowHorizontalLines(true); t.setShowVerticalLines(false);
    }

    private JTextField buildDateField() {
        JTextField f = new JTextField(LocalDate.now().toString(), 10);
        f.setBackground(BG_CARD_ALT); f.setForeground(TEXT_PRI); f.setCaretColor(TEXT_PRI);
        f.setBorder(BorderFactory.createCompoundBorder(
                new RoundedBorder(DIVIDER, 1, 6),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)
        ));
        f.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        return f;
    }

    private JTextField buildTextField(String placeholder, int cols) {
        JTextField f = new JTextField(cols);
        f.setBackground(BG_CARD_ALT); f.setForeground(TEXT_SEC); f.setCaretColor(TEXT_PRI);
        f.setBorder(BorderFactory.createCompoundBorder(
                new RoundedBorder(DIVIDER, 1, 6),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));
        f.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        f.setText(placeholder);
        f.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) { if (f.getText().equals(placeholder)) { f.setText(""); f.setForeground(TEXT_PRI); } }
            public void focusLost(FocusEvent e)   { if (f.getText().isEmpty()) { f.setText(placeholder); f.setForeground(TEXT_SEC); } }
        });
        return f;
    }

    private JComboBox<String> buildDeptCombo() {
        List<String> depts = userService.getAllUsers().stream()
                .map(User::getDepartment).filter(d -> d != null && !d.isBlank())
                .distinct().sorted().collect(Collectors.toList());
        depts.add(0, "All Departments");
        JComboBox<String> cb = new JComboBox<>(depts.toArray(new String[0]));
        styleCombo(cb);
        return cb;
    }

    private void styleCombo(JComboBox<?> cb) {
        cb.setBackground(BG_CARD_ALT); cb.setForeground(TEXT_PRI);
        cb.setFont(new Font("Segoe UI", Font.PLAIN, 12));
    }

    private JDialog buildProgressDialog(String message) {
        JDialog dlg = new JDialog((JFrame) SwingUtilities.getWindowAncestor(this), "Please Wait", true);
        dlg.setLayout(new BorderLayout(12, 12));
        dlg.getContentPane().setBackground(BG_CARD);
        JLabel lbl = new JLabel("  " + message, SwingConstants.CENTER);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 14)); lbl.setForeground(TEXT_PRI);
        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true); bar.setBackground(BG_CARD_ALT); bar.setForeground(ACCENT);
        dlg.add(lbl, BorderLayout.CENTER); dlg.add(bar, BorderLayout.SOUTH);
        dlg.setSize(300, 100); dlg.setLocationRelativeTo(this); dlg.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        return dlg;
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception e) { return null; }
    }

    private String safeOr(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val : fallback;
    }

    // ── Renderers ─────────────────────────────────────────────────────────────
    /** Colour-codes Role column in Users table */
    private class RoleColorRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(
                JTable t, Object v, boolean sel, boolean foc, int row, int col) {
            Component c = super.getTableCellRendererComponent(t, v, sel, foc, row, col);
            c.setBackground(sel ? ACCENT.darker() : BG_CARD_ALT);
            if (col == 2) { // Role column
                String role = String.valueOf(v);
                c.setForeground(switch (role) {
                    case "Admin"   -> ACCENT;
                    case "HOD"     -> ACCENT_AMB;
                    case "Faculty" -> ACCENT_CYAN;
                    default        -> ACCENT_BLUE;  // Student
                });
            } else {
                c.setForeground(TEXT_PRI);
            }
            return c;
        }
    }

    /** Colour-codes Status column in Attendance table */
    private class StatusColorRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(
                JTable t, Object v, boolean sel, boolean foc, int row, int col) {
            Component c = super.getTableCellRendererComponent(t, v, sel, foc, row, col);
            c.setBackground(sel ? ACCENT.darker() : BG_CARD_ALT);
            if (col == 5) { // Status column
                String status = String.valueOf(v);
                c.setForeground(switch (status) {
                    case "Present" -> ACCENT_GRN;
                    case "Late"    -> ACCENT_AMB;
                    default        -> ACCENT_PNK;
                });
            } else {
                c.setForeground(TEXT_PRI);
            }
            return c;
        }
    }

    /** Colour-codes the Attendance % column in the dept summary table */
    private class AttendancePctRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(
                JTable t, Object v, boolean sel, boolean foc, int row, int col) {
            Component c = super.getTableCellRendererComponent(t, v, sel, foc, row, col);
            c.setBackground(sel ? ACCENT.darker() : BG_CARD_ALT);
            if (col == 3) { // Attendance % column
                String pctStr = String.valueOf(v).replace("%", "");
                try {
                    double pct = Double.parseDouble(pctStr);
                    c.setForeground(pct >= 75 ? ACCENT_GRN : pct >= 50 ? ACCENT_AMB : ACCENT_PNK);
                } catch (NumberFormatException e) {
                    c.setForeground(TEXT_PRI);
                }
            } else {
                c.setForeground(TEXT_PRI);
            }
            return c;
        }
    }

    // ── Rounded border ────────────────────────────────────────────────────────
    private static class RoundedBorder extends AbstractBorder {
        private final Color c; private final int t, r;
        RoundedBorder(Color c, int t, int r) { this.c = c; this.t = t; this.r = r; }
        @Override public void paintBorder(Component comp, Graphics g, int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(c); g2.setStroke(new BasicStroke(t));
            g2.drawRoundRect(x, y, w - 1, h - 1, r * 2, r * 2);
            g2.dispose();
        }
        @Override public Insets getBorderInsets(Component c) { return new Insets(r, r, r, r); }
    }
}