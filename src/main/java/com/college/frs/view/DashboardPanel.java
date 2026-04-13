package com.college.frs.view;

import com.college.frs.model.UserProfile;
import com.college.frs.utils.UIUtils;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Ellipse2D;
import java.time.format.DateTimeFormatter;

/**
 * Student Dashboard — v5.1
 * Sections: Profile | Academic Details | Semester Performance | Address
 */
public class DashboardPanel extends JPanel {

    // ── Palette (FlatLaf Dark compatible) ──────────────────────────────────
    private static final Color BG_DARK        = new Color(0x1C1C2E);
    private static final Color BG_CARD        = new Color(0x252540);
    private static final Color BG_CARD_ALT    = new Color(0x2A2A45);
    private static final Color ACCENT_STUDENT = new Color(0x7C5CBF);   // purple
    private static final Color ACCENT_GREEN   = new Color(0x4CAF93);
    private static final Color ACCENT_BLUE    = new Color(0x5B9BF0);
    private static final Color ACCENT_AMBER   = new Color(0xF0A84E);
    private static final Color TEXT_PRIMARY   = new Color(0xEEEEFF);
    private static final Color TEXT_SECONDARY = new Color(0x9999BB);
    private static final Color TEXT_MUTED     = new Color(0x6666888);
    private static final Color DIVIDER        = new Color(0x3A3A5C);
    private static final Color BADGE_BG       = new Color(0x3D2F6A);

    private final UserProfile profile;
    private final Runnable    onLogout;

    // ── Demo academic data (replace with DB fetch when schema is extended) ──
    private static final String MARKS_10TH    = "87.4%";
    private static final String MARKS_12TH    = "82.1%";
    private static final String SCHOOL_NAME   = "Delhi Public School";
    private static final String BOARD         = "CBSE";
    private static final String GRADE_10      = "A+";
    private static final String SEM1_MARKS    = "74 / 100";
    private static final String SEM2_MARKS    = "79 / 100";
    private static final String CURRENT_CGPA  = "7.8";
    private static final String PERM_ADDRESS  = "45, Green Park, New Delhi — 110016";
    private static final String PRES_ADDRESS  = "Hostel Block-C, Room 214, College Campus";

    public DashboardPanel(UserProfile profile, Runnable onLogout) {
        this.profile  = profile;
        this.onLogout = onLogout;
        setBackground(BG_DARK);
        setLayout(new BorderLayout());
        buildUI();
    }

    // ════════════════════════════════════════════════════════════════════════
    //  BUILD UI
    // ════════════════════════════════════════════════════════════════════════
    private void buildUI() {
        // ── Top bar ─────────────────────────────────────────────────────────
        add(buildTopBar(), BorderLayout.NORTH);

        // ── Scrollable main content ──────────────────────────────────────────
        JPanel content = new JPanel();
        content.setBackground(BG_DARK);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(24, 28, 28, 28));

        // Row 1: Profile card + Attendance status side-by-side
        JPanel row1 = buildRow(buildProfileCard(), buildAttendanceCard());
        row1.setAlignmentX(LEFT_ALIGNMENT);
        content.add(row1);
        content.add(Box.createVerticalStrut(18));

        // Row 2: Academic Details card (full width)
        JPanel academicCard = buildAcademicDetailsCard();
        academicCard.setAlignmentX(LEFT_ALIGNMENT);
        content.add(academicCard);
        content.add(Box.createVerticalStrut(18));

        // Row 3: Semester Performance + Address
        JPanel row3 = buildRow(buildSemesterCard(), buildAddressCard());
        row3.setAlignmentX(LEFT_ALIGNMENT);
        content.add(row3);

        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BG_DARK);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
    }

    // ── Top bar ──────────────────────────────────────────────────────────────
    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(new Color(0x16162A));
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, DIVIDER),
                BorderFactory.createEmptyBorder(14, 28, 14, 28)
        ));

        // Left: breadcrumb
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        JLabel appLabel = new JLabel("FRS");
        appLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        appLabel.setForeground(ACCENT_STUDENT);
        JLabel sep = new JLabel("  /  Student Portal");
        sep.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        sep.setForeground(TEXT_SECONDARY);
        left.add(appLabel);
        left.add(sep);

        // Right: greeting + logout
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        right.setOpaque(false);
        JLabel greeting = new JLabel("Hi, " + firstName(profile.getName()) + " 👋");
        greeting.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        greeting.setForeground(TEXT_PRIMARY);

        JButton logoutBtn = buildPillButton("⏻  Logout", new Color(0x8B2020), new Color(0xC0392B));
        logoutBtn.addActionListener(e -> { if (onLogout != null) onLogout.run(); });

        right.add(greeting);
        right.add(logoutBtn);

        bar.add(left,  BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    // ── Row helper ───────────────────────────────────────────────────────────
    private JPanel buildRow(JPanel left, JPanel right) {
        JPanel row = new JPanel(new GridLayout(1, 2, 18, 0));
        row.setOpaque(false);
        row.add(left);
        row.add(right);
        return row;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  CARD: Profile
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildProfileCard() {
        JPanel card = createCard("🎓  Profile Information");

        // Avatar
        JPanel avatarRow = new JPanel(new FlowLayout(FlowLayout.CENTER));
        avatarRow.setOpaque(false);
        avatarRow.add(buildAvatar(profile.getName(), 72, ACCENT_STUDENT));
        card.add(avatarRow);
        card.add(Box.createVerticalStrut(10));

        // Name + role badge
        JLabel nameLabel = new JLabel(profile.getName(), SwingConstants.CENTER);
        nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        nameLabel.setForeground(TEXT_PRIMARY);
        nameLabel.setAlignmentX(CENTER_ALIGNMENT);
        card.add(nameLabel);
        card.add(Box.createVerticalStrut(4));

        JPanel badgeRow = new JPanel(new FlowLayout(FlowLayout.CENTER));
        badgeRow.setOpaque(false);
        badgeRow.add(buildBadge("STUDENT", ACCENT_STUDENT));
        card.add(badgeRow);
        card.add(Box.createVerticalStrut(14));

        addDivider(card);
        card.add(Box.createVerticalStrut(10));

        // Details grid
        String dept = profile.getDepartment() != null ? profile.getDepartment() : "Computer Science";
        String rollNo = profile.getEmployeeId() != null ? profile.getEmployeeId() : "CS2021001";

        addInfoRow(card, "📛  Roll Number",  rollNo);
        addInfoRow(card, "🏛  Department",    dept);
        addInfoRow(card, "📚  Course",        "B.Tech");
        addInfoRow(card, "📅  Year",          "3rd Year");
        addInfoRow(card, "🗓  Semester",      "6th Semester");
        addInfoRow(card, "📧  Email",         profile.getEmail()  != null ? profile.getEmail()  : "N/A");
        addInfoRow(card, "📱  Phone",         profile.getPhone()  != null ? profile.getPhone()  : "N/A");
        addInfoRow(card, "⚥  Gender",         profile.getGender() != null ? profile.getGender() : "N/A");

        return card;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  CARD: Attendance Status
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildAttendanceCard() {
        JPanel card = createCard("📋  Today's Attendance");

        // Big status badge
        String status = profile.getAttendanceStatus() != null ? profile.getAttendanceStatus() : "Present";
        boolean isLate = "Late".equalsIgnoreCase(status);
        Color statusColor = isLate ? ACCENT_AMBER : ACCENT_GREEN;
        String statusIcon = isLate ? "⚠" : "✓";

        JPanel bigBadge = new JPanel(new BorderLayout());
        bigBadge.setOpaque(true);
        bigBadge.setBackground(statusColor.darker().darker());
        bigBadge.setBorder(new RoundedBorder(statusColor, 2, 14));
        bigBadge.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));
        bigBadge.setPreferredSize(new Dimension(200, 56));

        JLabel statusLabel = new JLabel(statusIcon + "  " + status.toUpperCase(), SwingConstants.CENTER);
        statusLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        statusLabel.setForeground(statusColor);
        bigBadge.add(statusLabel, BorderLayout.CENTER);
        bigBadge.setAlignmentX(CENTER_ALIGNMENT);
        card.add(bigBadge);
        card.add(Box.createVerticalStrut(16));

        // Check-in time
        String checkIn = "—";
        if (profile.getCheckIn() != null) {
            checkIn = profile.getCheckIn().format(DateTimeFormatter.ofPattern("hh:mm a"));
        }
        addInfoRow(card, "🕐  Check-in Time",    checkIn);
        addInfoRow(card, "📅  Date",              java.time.LocalDate.now().toString());
        addInfoRow(card, "🎯  Confidence",        profile.getConfidence() > 0
                ? String.format("%.1f%%", profile.getConfidence()) : "—");

        card.add(Box.createVerticalStrut(14));
        addDivider(card);
        card.add(Box.createVerticalStrut(14));

        // Quick stats row
        JPanel statsRow = new JPanel(new GridLayout(1, 3, 10, 0));
        statsRow.setOpaque(false);
        statsRow.add(buildStatBox("92%",   "Attendance",  ACCENT_GREEN));
        statsRow.add(buildStatBox("7.8",   "CGPA",        ACCENT_BLUE));
        statsRow.add(buildStatBox("6th",   "Semester",    ACCENT_STUDENT));
        statsRow.setAlignmentX(CENTER_ALIGNMENT);
        statsRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
        card.add(statsRow);

        return card;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  CARD: Academic Details
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildAcademicDetailsCard() {
        JPanel card = createCard("🎖  Academic Details");
        card.setLayout(new BorderLayout(0, 0));

        // Inner grid: two columns
        JPanel grid = new JPanel(new GridLayout(1, 2, 20, 0));
        grid.setOpaque(false);
        grid.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));

        // Left: Schooling
        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));

        JLabel schoolHeading = sectionSubheading("🏫  School / Pre-University");
        left.add(schoolHeading);
        left.add(Box.createVerticalStrut(8));

        JPanel schoolGrid = new JPanel(new GridLayout(0, 2, 8, 6));
        schoolGrid.setOpaque(false);
        addGridPair(schoolGrid, "10th Marks",   MARKS_10TH);
        addGridPair(schoolGrid, "10th Grade",   GRADE_10);
        addGridPair(schoolGrid, "12th Marks",   MARKS_12TH);
        addGridPair(schoolGrid, "School Name",  SCHOOL_NAME);
        addGridPair(schoolGrid, "Board",        BOARD);
        left.add(schoolGrid);

        // Right: College
        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));

        JLabel collegeHeading = sectionSubheading("🎓  College Performance");
        right.add(collegeHeading);
        right.add(Box.createVerticalStrut(8));

        JPanel collegeGrid = new JPanel(new GridLayout(0, 2, 8, 6));
        collegeGrid.setOpaque(false);
        addGridPair(collegeGrid, "Course",        "B.Tech CSE");
        addGridPair(collegeGrid, "Duration",      "4 Years");
        addGridPair(collegeGrid, "Current CGPA",  CURRENT_CGPA);
        addGridPair(collegeGrid, "Backlogs",      "None");
        addGridPair(collegeGrid, "Qualification", profile.getQualification() != null
                ? profile.getQualification() : "B.Tech Pursuing");
        right.add(collegeGrid);

        grid.add(left);
        grid.add(right);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(BorderFactory.createEmptyBorder(6, 4, 4, 4));
        wrapper.add(grid, BorderLayout.CENTER);
        card.add(wrapper, BorderLayout.CENTER);

        return card;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  CARD: Semester Performance
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildSemesterCard() {
        JPanel card = createCard("📈  Semester Performance");

        String[][] semData = {
                {"Semester 1", "74 / 100", "7.4", "A"},
                {"Semester 2", "79 / 100", "7.9", "A"},
                {"Semester 3", "81 / 100", "8.1", "A+"},
                {"Semester 4", "76 / 100", "7.6", "A"},
                {"Semester 5", "83 / 100", "8.3", "A+"},
                {"Semester 6", "In Progress", "—", "—"},
        };
        String[] cols = {"Semester", "Marks", "SGPA", "Grade"};

        JTable table = buildStyledTable(semData, cols);
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createLineBorder(DIVIDER, 1));
        sp.setBackground(BG_CARD_ALT);
        sp.getViewport().setBackground(BG_CARD_ALT);
        sp.setAlignmentX(LEFT_ALIGNMENT);
        sp.setMaximumSize(new Dimension(Integer.MAX_VALUE, 180));
        card.add(sp);

        return card;
    }

    // ════════════════════════════════════════════════════════════════════════
    //  CARD: Address
    // ════════════════════════════════════════════════════════════════════════
    private JPanel buildAddressCard() {
        JPanel card = createCard("🏠  Address Details");

        String permanentAddr = profile.getAddress() != null ? profile.getAddress() : PERM_ADDRESS;

        card.add(sectionSubheading("Permanent Address"));
        card.add(Box.createVerticalStrut(6));
        card.add(buildAddressBlock(permanentAddr));
        card.add(Box.createVerticalStrut(14));
        addDivider(card);
        card.add(Box.createVerticalStrut(14));

        card.add(sectionSubheading("Present Address"));
        card.add(Box.createVerticalStrut(6));
        card.add(buildAddressBlock(PRES_ADDRESS));
        card.add(Box.createVerticalStrut(14));

        return card;
    }

    private JPanel buildAddressBlock(String text) {
        JPanel block = new JPanel();
        block.setBackground(BG_CARD_ALT);
        block.setBorder(BorderFactory.createCompoundBorder(
                new RoundedBorder(DIVIDER, 1, 8),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));
        block.setLayout(new BorderLayout());
        block.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
        block.setAlignmentX(LEFT_ALIGNMENT);

        JLabel label = new JLabel("<html><body style='width:200px'>" + text + "</body></html>");
        label.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        label.setForeground(TEXT_PRIMARY);
        block.add(label, BorderLayout.CENTER);
        return block;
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

        JLabel heading = new JLabel(title);
        heading.setFont(new Font("Segoe UI", Font.BOLD, 14));
        heading.setForeground(TEXT_PRIMARY);
        heading.setAlignmentX(LEFT_ALIGNMENT);
        card.add(heading);
        card.add(Box.createVerticalStrut(12));
        addDivider(card);
        card.add(Box.createVerticalStrut(12));

        return card;
    }

    private void addInfoRow(JPanel parent, String label, String value) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        row.setAlignmentX(LEFT_ALIGNMENT);

        JLabel lbl = new JLabel(label);
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lbl.setForeground(TEXT_SECONDARY);
        lbl.setPreferredSize(new Dimension(140, 20));

        JLabel val = new JLabel(value);
        val.setFont(new Font("Segoe UI", Font.BOLD, 12));
        val.setForeground(TEXT_PRIMARY);

        row.add(lbl, BorderLayout.WEST);
        row.add(val, BorderLayout.CENTER);
        parent.add(row);
        parent.add(Box.createVerticalStrut(4));
    }

    private void addGridPair(JPanel grid, String label, String value) {
        JLabel lbl = new JLabel(label);
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lbl.setForeground(TEXT_SECONDARY);

        JLabel val = new JLabel(value);
        val.setFont(new Font("Segoe UI", Font.BOLD, 12));
        val.setForeground(TEXT_PRIMARY);

        grid.add(lbl);
        grid.add(val);
    }

    private void addDivider(JPanel parent) {
        JSeparator sep = new JSeparator();
        sep.setForeground(DIVIDER);
        sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        sep.setAlignmentX(LEFT_ALIGNMENT);
        parent.add(sep);
    }

    private JLabel sectionSubheading(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lbl.setForeground(ACCENT_STUDENT);
        lbl.setAlignmentX(LEFT_ALIGNMENT);
        return lbl;
    }

    private JPanel buildStatBox(String value, String label, Color accent) {
        JPanel box = new JPanel();
        box.setBackground(BG_CARD_ALT);
        box.setBorder(new RoundedBorder(accent.darker(), 1, 10));
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        JLabel valLbl = new JLabel(value, SwingConstants.CENTER);
        valLbl.setFont(new Font("Segoe UI", Font.BOLD, 18));
        valLbl.setForeground(accent);
        valLbl.setAlignmentX(CENTER_ALIGNMENT);

        JLabel nameLbl = new JLabel(label, SwingConstants.CENTER);
        nameLbl.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        nameLbl.setForeground(TEXT_SECONDARY);
        nameLbl.setAlignmentX(CENTER_ALIGNMENT);

        box.add(Box.createVerticalGlue());
        box.add(valLbl);
        box.add(Box.createVerticalStrut(2));
        box.add(nameLbl);
        box.add(Box.createVerticalGlue());
        return box;
    }

    private JPanel buildBadge(String text, Color color) {
        JPanel badge = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 4));
        badge.setBackground(color.darker().darker());
        badge.setBorder(new RoundedBorder(color, 1, 10));

        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 10));
        lbl.setForeground(color);
        badge.add(lbl);
        return badge;
    }

    private JLabel buildAvatar(String name, int size, Color color) {
        return new JLabel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color.darker());
                g2.fill(new Ellipse2D.Float(0, 0, size, size));
                g2.setColor(color);
                g2.setStroke(new BasicStroke(2f));
                g2.draw(new Ellipse2D.Float(1, 1, size - 2, size - 2));
                String init = name != null && !name.isEmpty()
                        ? String.valueOf(name.charAt(0)).toUpperCase() : "?";
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Segoe UI", Font.BOLD, size / 2));
                FontMetrics fm = g2.getFontMetrics();
                int tx = (size - fm.stringWidth(init)) / 2;
                int ty = (size - fm.getHeight()) / 2 + fm.getAscent();
                g2.drawString(init, tx, ty);
                g2.dispose();
            }
            { setPreferredSize(new Dimension(size, size)); setOpaque(false); }
        };
    }

    private JButton buildPillButton(String text, Color bg, Color hover) {
        JButton btn = new JButton(text) {
            boolean hovered = false;
            { addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                public void mouseExited(MouseEvent e)  { hovered = false; repaint(); }
            }); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(hovered ? hover : bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
                g2.setColor(Color.WHITE);
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(getText(),
                        (getWidth() - fm.stringWidth(getText())) / 2,
                        (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
        };
        btn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btn.setPreferredSize(new Dimension(110, 32));
        btn.setBorderPainted(false);
        btn.setContentAreaFilled(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private JTable buildStyledTable(String[][] data, String[] cols) {
        JTable table = new JTable(data, cols) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table.setBackground(BG_CARD_ALT);
        table.setForeground(TEXT_PRIMARY);
        table.setGridColor(DIVIDER);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setRowHeight(26);
        table.getTableHeader().setBackground(new Color(0x1E1E38));
        table.getTableHeader().setForeground(TEXT_SECONDARY);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        table.setSelectionBackground(ACCENT_STUDENT.darker());
        table.setSelectionForeground(Color.WHITE);
        return table;
    }

    private String firstName(String name) {
        if (name == null) return "";
        return name.split(" ")[0];
    }

    // ── Rounded border helper ────────────────────────────────────────────────
    private static class RoundedBorder extends AbstractBorder {
        private final Color color;
        private final int   thickness, radius;
        RoundedBorder(Color c, int t, int r) { color = c; thickness = t; radius = r; }
        @Override public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(thickness));
            g2.drawRoundRect(x, y, w - 1, h - 1, radius * 2, radius * 2);
            g2.dispose();
        }
        @Override public Insets getBorderInsets(Component c) {
            return new Insets(radius, radius, radius, radius);
        }
    }
}