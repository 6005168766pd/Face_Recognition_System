package com.college.frs.view;

import com.college.frs.controller.AppController;
import com.college.frs.model.AttendanceRecord;
import com.college.frs.utils.ExportUtils;
import com.college.frs.utils.UIUtils;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Panel for viewing, filtering, and exporting attendance records.
 */
public class AttendancePanel extends JPanel {

    private final AppController controller;

    // ── Table ─────────────────────────────────────────────────
    private DefaultTableModel tableModel;
    private JTable            table;

    // ── Filter controls ───────────────────────────────────────
    private JTextField  dateFromField;
    private JTextField  dateToField;

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
    private static final DateTimeFormatter D_FMT  = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter INPUT   = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // ── Columns ───────────────────────────────────────────────
    private static final String[] COLUMNS = {
        "No.", "Name", "Department", "Date", "Check-in", "Status", "Confidence"
    };

    public AttendancePanel(AppController controller) {
        this.controller = controller;
        setLayout(new BorderLayout(0, 0));
        setBackground(UIUtils.BG_PANEL);
        buildUI();
        loadAll();
    }

    // ── UI ────────────────────────────────────────────────────

    private void buildUI() {
        // Header
        add(UIUtils.createHeaderPanel("📋  Attendance Records",
                UIUtils.SIDEBAR_BG, new Color(52, 73, 94)), BorderLayout.NORTH);

        // Toolbar
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(Color.WHITE);
        toolbar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(220, 220, 220)));

        dateFromField = UIUtils.styledField(10);
        dateFromField.setToolTipText("yyyy-MM-dd");
        dateFromField.setText(LocalDate.now().withDayOfMonth(1).toString());

        dateToField = UIUtils.styledField(10);
        dateToField.setToolTipText("yyyy-MM-dd");
        dateToField.setText(LocalDate.now().toString());

        JButton filterBtn   = UIUtils.primaryButton("🔍  Filter");
        JButton todayBtn    = UIUtils.createButton("Today",    UIUtils.ACCENT,   Color.WHITE);
        JButton allBtn      = UIUtils.createButton("All",      UIUtils.PRIMARY,  Color.WHITE);
        JButton exportPDF   = UIUtils.warningButton("⬇ PDF");
        JButton exportExcel = UIUtils.successButton("⬇ Excel");

        toolbar.add(new JLabel("From:"));
        toolbar.add(dateFromField);
        toolbar.add(new JLabel("To:"));
        toolbar.add(dateToField);
        toolbar.add(filterBtn);
        toolbar.add(todayBtn);
        toolbar.add(allBtn);
        toolbar.add(Box.createHorizontalStrut(30));
        toolbar.add(new JLabel("Export:"));
        toolbar.add(exportPDF);
        toolbar.add(exportExcel);
        add(toolbar, BorderLayout.PAGE_START);

        // Table
        tableModel = new DefaultTableModel(COLUMNS, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(tableModel);
        table.setFont(UIUtils.FONT_BODY);
        table.setRowHeight(32);
        table.setShowVerticalLines(false);
        table.setSelectionBackground(new Color(213, 232, 252));
        table.setGridColor(new Color(240, 240, 240));
        table.setIntercellSpacing(new Dimension(0, 0));

        JTableHeader header = table.getTableHeader();
        header.setFont(UIUtils.FONT_LABEL);
        header.setBackground(UIUtils.PRIMARY);
        header.setForeground(Color.WHITE);
        header.setPreferredSize(new Dimension(0, 36));

        // Column widths
        TableColumnModel cm = table.getColumnModel();
        cm.getColumn(0).setMaxWidth(50);
        cm.getColumn(3).setPreferredWidth(90);
        cm.getColumn(4).setPreferredWidth(130);
        cm.getColumn(5).setPreferredWidth(80);
        cm.getColumn(6).setPreferredWidth(90);

        // Custom renderer for Status column
        cm.getColumn(5).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v,
                    boolean sel, boolean foc, int r, int c) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                lbl.setHorizontalAlignment(SwingConstants.CENTER);
                if (!sel) {
                    String s = v != null ? v.toString() : "";
                    lbl.setForeground("Present".equals(s) ? UIUtils.ACCENT :
                                      "Late"   .equals(s) ? UIUtils.WARNING : UIUtils.DANGER);
                    lbl.setFont(UIUtils.FONT_LABEL);
                }
                return lbl;
            }
        });

        // Alternate row colours
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v,
                    boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                if (!sel) comp.setBackground(r % 2 == 0 ? Color.WHITE : new Color(248, 248, 252));
                ((JLabel) comp).setBorder(new EmptyBorder(0, 8, 0, 8));
                return comp;
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        add(scroll, BorderLayout.CENTER);

        // Status bar
        JLabel countLabel = new JLabel("Loading…");
        countLabel.setFont(UIUtils.FONT_SMALL);
        countLabel.setForeground(UIUtils.TEXT_SECONDARY);
        countLabel.setBorder(new EmptyBorder(4, 14, 6, 14));
        add(countLabel, BorderLayout.SOUTH);

        // ── Action listeners ──
        filterBtn.addActionListener(e -> filterByDateRange(countLabel));
        todayBtn .addActionListener(e -> loadToday(countLabel));
        allBtn   .addActionListener(e -> loadAll(countLabel));

        exportPDF.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new java.io.File("attendance_" + LocalDate.now() + ".pdf"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                List<AttendanceRecord> recs = controller.getAttendanceService().getAll();
                if (ExportUtils.exportAttendanceToPDF(recs, fc.getSelectedFile().getAbsolutePath())) {
                    JOptionPane.showMessageDialog(this, "PDF exported successfully!", "Export", JOptionPane.INFORMATION_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(this, "PDF export failed.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        exportExcel.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new java.io.File("attendance_" + LocalDate.now() + ".xlsx"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                List<AttendanceRecord> recs = controller.getAttendanceService().getAll();
                if (ExportUtils.exportAttendanceToExcel(recs, fc.getSelectedFile().getAbsolutePath())) {
                    JOptionPane.showMessageDialog(this, "Excel exported successfully!", "Export", JOptionPane.INFORMATION_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(this, "Excel export failed.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
    }

    // ── Data loaders ──────────────────────────────────────────

    public void loadAll() { loadAll(null); }

    private void loadAll(JLabel countLabel) {
        runInBackground(() -> controller.getAttendanceService().getAll(), countLabel);
    }

    private void loadToday(JLabel countLabel) {
        runInBackground(() -> controller.getAttendanceService().getByDate(LocalDate.now()), countLabel);
    }

    private void filterByDateRange(JLabel countLabel) {
        try {
            LocalDate from = LocalDate.parse(dateFromField.getText().trim(), INPUT);
            LocalDate to   = LocalDate.parse(dateToField  .getText().trim(), INPUT);
            runInBackground(() -> controller.getAttendanceService().getByDateRange(from, to), countLabel);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "Invalid date format. Use yyyy-MM-dd.", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void runInBackground(java.util.function.Supplier<List<AttendanceRecord>> supplier,
                                  JLabel countLabel) {
        SwingWorker<List<AttendanceRecord>, Void> w = new SwingWorker<>() {
            @Override protected List<AttendanceRecord> doInBackground() { return supplier.get(); }
            @Override protected void done() {
                try {
                    fillTable(get(), countLabel);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(AttendancePanel.this,
                            "Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        w.execute();
    }

    private void fillTable(List<AttendanceRecord> records, JLabel countLabel) {
        tableModel.setRowCount(0);
        int no = 1;
        for (AttendanceRecord r : records) {
            tableModel.addRow(new Object[]{
                no++,
                r.getUserName()   != null ? r.getUserName()   : "—",
                r.getDepartment() != null ? r.getDepartment() : "—",
                r.getDate()       != null ? r.getDate().format(D_FMT) : "—",
                r.getCheckIn()    != null ? r.getCheckIn().format(DT_FMT) : "—",
                r.getStatus()     != null ? r.getStatus()     : "—",
                String.format("%.1f", r.getConfidence())
            });
        }
        if (countLabel != null) {
            countLabel.setText("Showing " + records.size() + " record(s)");
        }
    }
}
