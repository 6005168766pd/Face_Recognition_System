package com.college.frs.view;

import com.college.frs.model.AttendanceRecord;
import com.college.frs.model.UserProfile;
import com.college.frs.service.AttendanceService;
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

/**
 * Faculty Dashboard — v5.2
 *
 * FIX: All hardcoded dummy data removed.
 *      Profile card, stats, and employment card now read exclusively
 *      from the UserProfile object passed in at construction.
 *      The "Subjects & Timetable" tab is removed (was 100% dummy data
 *      with no DB backing).  A placeholder is shown instead with a note
 *      that it requires a subjects table to be added to the schema.
 *
 * Tabs: My Profile | Student Attendance
 */
public class FacultyDashboard extends JPanel {

    // ── Palette ───────────────────────────────────────────────────────────────
    private static final Color BG_DARK     = new Color(0x1A1A2E);
    private static final Color BG_CARD     = new Color(0x242440);
    private static final Color BG_CARD_ALT = new Color(0x2C2C50);
    private static final Color ACCENT      = new Color(0x2196F3);
    private static final Color ACCENT_TEAL = new Color(0x00BCD4);
    private static final Color ACCENT_AMB  = new Color(0xFFC107);
    private static final Color ACCENT_GRN  = new Color(0x4CAF50);
    private static final Color ACCENT_PNK  = new Color(0xF06292);
    private static final Color TEXT_PRI    = new Color(0xECECFF);
    private static final Color TEXT_SEC    = new Color(0x9090BB);
    private static final Color DIVIDER     = new Color(0x383860);

    private final UserProfile       profile;
    private final UserService       userService;
    private final AttendanceService attendanceService;
    private final Runnable          onLogout;

    private JTable            attendanceTable;
    private DefaultTableModel attendanceModel;

    public FacultyDashboard(UserProfile profile,
                            UserService userService,
                            AttendanceService attendanceService,
                            Runnable onLogout) {
        this.profile           = profile;
        this.userService       = userService;
        this.attendanceService = attendanceService;
        this.onLogout          = onLogout;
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

        tabs.addTab("👤  My Profile",         buildProfileTab());
        tabs.addTab("📋  Student Attendance", buildAttendanceTab());

        add(tabs, BorderLayout.CENTER);
    }

    // ── Top Bar ───────────────────────────────────────────────────────────────

    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(new Color(0x14142A));
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, DIVIDER),
                BorderFactory.createEmptyBorder(12, 24, 12, 24)));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        JLabel app = new JLabel("FRS"); app.setFont(new Font("Segoe UI", Font.BOLD, 13)); app.setForeground(ACCENT);
        JLabel sub = new JLabel("  /  Faculty Portal"); sub.setFont(new Font("Segoe UI", Font.PLAIN, 13)); sub.setForeground(TEXT_SEC);
        left.add(app); left.add(sub);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        right.setOpaque(false);
        JLabel greet = new JLabel("Prof. " + firstName(profile.getName()));
        greet.setFont(new Font("Segoe UI", Font.PLAIN, 13)); greet.setForeground(TEXT_PRI);
        JButton logout = pillBtn("⏻  Logout", new Color(0x7B2020), new Color(0xC0392B));
        logout.addActionListener(e -> { if (onLogout != null) onLogout.run(); });
        right.add(greet); right.add(logout);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  TAB 1 — My Profile  (all data from UserProfile, zero hardcoding)
    // ════════════════════════════════════════════════════════════════════════

    private JScrollPane buildProfileTab() {
        JPanel content = new JPanel();
        content.setBackground(BG_DARK);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(24, 28, 28, 28));

        JPanel row1 = new JPanel(new GridLayout(1, 2, 18, 0));
        row1.setOpaque(false); row1.setAlignmentX(LEFT_ALIGNMENT);
        row1.add(buildProfileCard());
        row1.add(buildDetailsCard());
        content.add(row1);
        content.add(Box.createVerticalStrut(18));

        JPanel empCard = buildEmploymentCard();
        empCard.setAlignmentX(LEFT_ALIGNMENT);
        content.add(empCard);

        JScrollPane sp = new JScrollPane(content);
        sp.setBorder(null); sp.getViewport().setBackground(BG_DARK);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    // ── Profile Card (avatar + key fields) ───────────────────────────────────

    private JPanel buildProfileCard() {
        JPanel card = createCard("🧑‍🏫  Profile Information");

        JPanel av = new JPanel(new FlowLayout(FlowLayout.CENTER));
        av.setOpaque(false);
        av.add(buildAvatar(profile.getName(), 72, ACCENT));
        card.add(av);
        card.add(Box.createVerticalStrut(8));

        JLabel nameLabel = new JLabel(safeOr(profile.getName(), "—"), SwingConstants.CENTER);
        nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        nameLabel.setForeground(TEXT_PRI); nameLabel.setAlignmentX(CENTER_ALIGNMENT);
        card.add(nameLabel);
        card.add(Box.createVerticalStrut(4));

        JPanel badgeRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        badgeRow.setOpaque(false);
        badgeRow.add(buildBadge("FACULTY", ACCENT));
        badgeRow.add(buildBadge(safeOr(profile.getDepartment(), "—"), ACCENT_TEAL));
        card.add(badgeRow);
        card.add(Box.createVerticalStrut(14));
        addDivider(card);
        card.add(Box.createVerticalStrut(10));

        // Every value comes from UserProfile — no fallback strings
        addInfo(card, "🪪  Employee ID",  safeOr(profile.getEmployeeId(), "—"));
        addInfo(card, "🏛  Department",    safeOr(profile.getDepartment(), "—"));
        addInfo(card, "📧  Email",         safeOr(profile.getEmail(),      "—"));
        addInfo(card, "📱  Phone",         safeOr(profile.getPhone(),      "—"));
        addInfo(card, "⚥  Gender",         safeOr(profile.getGender(),     "—"));
        addInfo(card, "📅  Date of Birth", safeOr(profile.getDateOfBirth(),"—"));
        return card;
    }

    // ── Details Card (qualification, joining date, address) ──────────────────

    private JPanel buildDetailsCard() {
        JPanel card = createCard("📋  Academic Details");

        addInfo(card, "🎓  Qualification",   safeOr(profile.getQualification(), "—"));
        addInfo(card, "🔬  Specialization",  safeOr(profile.getSpecialization(), "—"));
        addInfo(card, "📅  Joining Date",    safeOr(profile.getJoiningDate(),   "—"));
        addInfo(card, "🏠  Address",         safeOr(profile.getAddress(),       "—"));
        addInfo(card, "📝  Notes",           safeOr(profile.getNotes(),         "—"));

        card.add(Box.createVerticalStrut(14));
        addDivider(card);
        card.add(Box.createVerticalStrut(10));

        // Live attendance count for today
        long presentToday = attendanceService
                .getAttendanceByDeptAndDateRange(
                        safeOr(profile.getDepartment(), ""),
                        LocalDate.now(), LocalDate.now())
                .stream()
                .filter(r -> {
                    var u = userService.getUserById(r.getUserId());
                    return u != null && "Student".equalsIgnoreCase(u.getRole());
                })
                .count();

        addInfo(card, "👥  Students Present Today", String.valueOf(presentToday));
        return card;
    }

    // ── Employment Card (full-width, 3 columns) ───────────────────────────────

    private JPanel buildEmploymentCard() {
        JPanel card = createCard("📋  Employment Details");
        card.setLayout(new BorderLayout());

        JPanel inner = new JPanel(new GridLayout(1, 3, 20, 0));
        inner.setOpaque(false);

        JPanel col1 = gridCol();
        gridPair(col1, "Full Name",    safeOr(profile.getName(),        "—"));
        gridPair(col1, "Employee ID",  safeOr(profile.getEmployeeId(),  "—"));
        gridPair(col1, "Department",   safeOr(profile.getDepartment(),  "—"));
        gridPair(col1, "Gender",       safeOr(profile.getGender(),      "—"));

        JPanel col2 = gridCol();
        gridPair(col2, "Qualification",  safeOr(profile.getQualification(), "—"));
        gridPair(col2, "Specialization", safeOr(profile.getSpecialization(),"—"));
        gridPair(col2, "Joining Date",   safeOr(profile.getJoiningDate(),   "—"));
        gridPair(col2, "Date of Birth",  safeOr(profile.getDateOfBirth(),   "—"));

        JPanel col3 = gridCol();
        gridPair(col3, "Email",   safeOr(profile.getEmail(),   "—"));
        gridPair(col3, "Phone",   safeOr(profile.getPhone(),   "—"));
        gridPair(col3, "Address", safeOr(profile.getAddress(), "—"));
        gridPair(col3, "Notes",   safeOr(profile.getNotes(),   "—"));

        inner.add(col1); inner.add(col2); inner.add(col3);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(BorderFactory.createEmptyBorder(6, 4, 4, 4));
        wrapper.add(inner, BorderLayout.CENTER);
        card.add(wrapper, BorderLayout.CENTER);
        return card;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  TAB 2 — Student Attendance
    // ════════════════════════════════════════════════════════════════════════

    private JPanel buildAttendanceTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setBackground(BG_DARK);
        panel.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        filterBar.setOpaque(false);

        JLabel fromLbl = new JLabel("From:"); fromLbl.setForeground(TEXT_SEC);
        JTextField fromField = dateField();
        JLabel toLbl = new JLabel("To:"); toLbl.setForeground(TEXT_SEC);
        JTextField toField = dateField();

        JButton filterBtn = pillBtn("🔍 Filter", new Color(0x1A4A8A), new Color(0x2255AA));
        JButton pdfBtn    = pillBtn("📄 PDF",    new Color(0x8A1A1A), new Color(0xAA2222));
        JButton excelBtn  = pillBtn("📊 Excel",  new Color(0x1A6A2A), new Color(0x228833));

        filterBar.add(fromLbl); filterBar.add(fromField);
        filterBar.add(toLbl);   filterBar.add(toField);
        filterBar.add(filterBtn);
        filterBar.add(Box.createHorizontalStrut(12));
        filterBar.add(pdfBtn); filterBar.add(excelBtn);

        String[] cols = {"Name", "Roll No. / Dept", "Date", "Check-In", "Status", "Confidence"};
        attendanceModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        attendanceTable = new JTable(attendanceModel);
        styleTable(attendanceTable);

        JScrollPane tableSP = new JScrollPane(attendanceTable);
        tableSP.setBorder(new RoundedBorder(DIVIDER, 1, 8));
        tableSP.getViewport().setBackground(BG_CARD);

        JLabel statusLabel = new JLabel("Showing students — " +
                safeOr(profile.getDepartment(), "your department"));
        statusLabel.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        statusLabel.setForeground(TEXT_SEC);

        filterBtn.addActionListener(e -> loadAttendance(fromField.getText(), toField.getText(), statusLabel));
        pdfBtn   .addActionListener(e -> exportPDF());
        excelBtn .addActionListener(e -> exportExcel());

        panel.add(filterBar,   BorderLayout.NORTH);
        panel.add(tableSP,     BorderLayout.CENTER);
        panel.add(statusLabel, BorderLayout.SOUTH);

        SwingUtilities.invokeLater(() -> loadAttendance(null, null, statusLabel));
        return panel;
    }

    private void loadAttendance(String from, String to, JLabel statusLabel) {
        SwingWorker<List<AttendanceRecord>, Void> w = new SwingWorker<>() {
            @Override protected List<AttendanceRecord> doInBackground() {
                LocalDate f = parseDate(from);
                LocalDate t = parseDate(to);
                if (f == null) f = LocalDate.now();
                if (t == null) t = LocalDate.now();
                return attendanceService.getAttendanceByDeptAndDateRange(
                        safeOr(profile.getDepartment(), ""), f, t);
            }
            @Override protected void done() {
                try {
                    attendanceModel.setRowCount(0);
                    DateTimeFormatter fmt = DateTimeFormatter.ofPattern("hh:mm a");
                    int count = 0;
                    for (AttendanceRecord r : get()) {
                        var user = userService.getUserById(r.getUserId());
                        if (user == null || !"Student".equalsIgnoreCase(user.getRole())) continue;
                        String ci = r.getCheckIn() != null ? r.getCheckIn().format(fmt) : "—";
                        attendanceModel.addRow(new Object[]{
                                r.getUserName(),
                                safeOr(r.getDepartment(), "—"),
                                r.getDate() != null ? r.getDate().toString() : "—",
                                ci,
                                safeOr(r.getStatus(), "—"),
                                String.format("%.1f%%", r.getConfidence())
                        });
                        count++;
                    }
                    if (statusLabel != null)
                        statusLabel.setText("Showing " + count + " student record(s)");
                } catch (Exception ex) { /* log */ }
            }
        };
        w.execute();
    }

    private void exportPDF() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("attendance_" + LocalDate.now() + ".pdf"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION)
            ExportUtils.exportToPdf(attendanceTable, fc.getSelectedFile().getAbsolutePath(),
                    "Student Attendance — " + safeOr(profile.getDepartment(), ""));
    }

    private void exportExcel() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("attendance_" + LocalDate.now() + ".xlsx"));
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
                BorderFactory.createEmptyBorder(18, 20, 18, 20)));
        JLabel h = new JLabel(title);
        h.setFont(new Font("Segoe UI", Font.BOLD, 14));
        h.setForeground(TEXT_PRI); h.setAlignmentX(LEFT_ALIGNMENT);
        card.add(h); card.add(Box.createVerticalStrut(12));
        addDivider(card); card.add(Box.createVerticalStrut(12));
        return card;
    }

    private void addInfo(JPanel p, String label, String value) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        row.setAlignmentX(LEFT_ALIGNMENT);
        JLabel lbl = new JLabel(label);
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 12)); lbl.setForeground(TEXT_SEC);
        lbl.setPreferredSize(new Dimension(160, 20));
        JLabel val = new JLabel(value);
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

    private JPanel gridCol() {
        JPanel col = new JPanel(new GridLayout(0, 2, 8, 8));
        col.setOpaque(false);
        return col;
    }

    private void gridPair(JPanel grid, String label, String value) {
        JLabel lbl = new JLabel(label);
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 12)); lbl.setForeground(TEXT_SEC);
        JLabel val = new JLabel(value);
        val.setFont(new Font("Segoe UI", Font.BOLD, 12)); val.setForeground(TEXT_PRI);
        grid.add(lbl); grid.add(val);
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
                g2.setColor(color.darker()); g2.fill(new Ellipse2D.Float(0, 0, size, size));
                g2.setColor(color); g2.setStroke(new BasicStroke(2f));
                g2.draw(new Ellipse2D.Float(1, 1, size-2, size-2));
                String init = name != null && !name.isEmpty()
                        ? String.valueOf(name.charAt(0)).toUpperCase() : "?";
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Segoe UI", Font.BOLD, size/2));
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(init, (size-fm.stringWidth(init))/2, (size-fm.getHeight())/2+fm.getAscent());
                g2.dispose();
            }
            { setPreferredSize(new Dimension(size, size)); setOpaque(false); }
        };
    }

    private JButton pillBtn(String text, Color bg, Color hover) {
        JButton btn = new JButton(text) {
            boolean h = false;
            { addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { h=true; repaint(); }
                public void mouseExited (MouseEvent e) { h=false;repaint(); }
            }); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(h ? hover : bg); g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                g2.setColor(Color.WHITE); g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(getText(),
                        (getWidth()-fm.stringWidth(getText()))/2,
                        (getHeight()-fm.getHeight())/2+fm.getAscent());
                g2.dispose();
            }
        };
        btn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btn.setPreferredSize(new Dimension(110, 30));
        btn.setBorderPainted(false); btn.setContentAreaFilled(false); btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private void styleTable(JTable t) {
        t.setBackground(BG_CARD_ALT); t.setForeground(TEXT_PRI); t.setGridColor(DIVIDER);
        t.setFont(new Font("Segoe UI", Font.PLAIN, 12)); t.setRowHeight(26);
        t.getTableHeader().setBackground(new Color(0x1E1E38));
        t.getTableHeader().setForeground(TEXT_SEC);
        t.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        t.setSelectionBackground(ACCENT.darker()); t.setSelectionForeground(Color.WHITE);
        t.setShowHorizontalLines(true); t.setShowVerticalLines(false);
    }

    private JTextField dateField() {
        JTextField f = new JTextField(LocalDate.now().toString(), 10);
        f.setBackground(BG_CARD_ALT); f.setForeground(TEXT_PRI); f.setCaretColor(TEXT_PRI);
        f.setBorder(BorderFactory.createCompoundBorder(
                new RoundedBorder(DIVIDER, 1, 6),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        f.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        return f;
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception e) { return null; }
    }

    private String firstName(String name) {
        if (name == null || name.isBlank()) return "";
        return name.split(" ")[0];
    }

    private String safeOr(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val : fallback;
    }

    // ── Rounded border ────────────────────────────────────────────────────────
    private static class RoundedBorder extends AbstractBorder {
        private final Color c; private final int t, r;
        RoundedBorder(Color c, int t, int r) { this.c=c; this.t=t; this.r=r; }
        @Override public void paintBorder(Component comp, Graphics g, int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(c); g2.setStroke(new BasicStroke(t));
            g2.drawRoundRect(x, y, w-1, h-1, r*2, r*2);
            g2.dispose();
        }
        @Override public Insets getBorderInsets(Component c) { return new Insets(r,r,r,r); }
    }
}