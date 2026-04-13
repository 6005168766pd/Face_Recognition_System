package com.college.frs.view;

import com.college.frs.controller.AppController;
import com.college.frs.model.User;
import com.college.frs.model.UserDetails;
import com.college.frs.utils.UIUtils;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.*;
import java.awt.*;
import java.util.List;

/**
 * Admin panel for listing, searching, adding, editing and deleting users.
 */
public class UserManagementPanel extends JPanel {

    private final AppController   controller;
    private DefaultTableModel     tableModel;
    private JTable                table;
    private JTextField            searchField;

    private static final int COL_ID=0, COL_NAME=1, COL_DEPT=2, COL_ROLE=3, COL_EMAIL=4, COL_PHONE=5;

    public UserManagementPanel(AppController controller) {
        this.controller = controller;
        setLayout(new BorderLayout());
        setBackground(UIUtils.BG_PANEL);
        buildUI();
        loadData();
    }

    private void buildUI() {
        add(UIUtils.createHeaderPanel("Manage Users", UIUtils.SIDEBAR_BG, new Color(52,73,94)), BorderLayout.NORTH);

        // Toolbar
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT,10,10));
        toolbar.setBackground(Color.WHITE);
        toolbar.setBorder(BorderFactory.createMatteBorder(0,0,1,0,new Color(220,220,220)));
        JButton addBtn    = UIUtils.successButton("+ Add User");
        JButton editBtn   = UIUtils.primaryButton("Edit");
        JButton deleteBtn = UIUtils.dangerButton("Delete");
        searchField = UIUtils.styledField(20);
        toolbar.add(addBtn); toolbar.add(editBtn); toolbar.add(deleteBtn);
        toolbar.add(Box.createHorizontalStrut(20));
        toolbar.add(new JLabel("Search:")); toolbar.add(searchField);
        add(toolbar, BorderLayout.PAGE_START);

        // Table
        tableModel = new DefaultTableModel(
            new String[]{"ID","Name","Department","Role","Email","Phone"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(tableModel);
        table.setFont(UIUtils.FONT_BODY);
        table.setRowHeight(32);
        table.setShowVerticalLines(false);
        table.setSelectionBackground(new Color(213,232,252));
        table.setGridColor(new Color(240,240,240));
        JTableHeader header = table.getTableHeader();
        header.setFont(UIUtils.FONT_LABEL);
        header.setBackground(UIUtils.PRIMARY);
        header.setForeground(Color.WHITE);
        header.setPreferredSize(new Dimension(0,36));

        table.getColumnModel().getColumn(COL_ID).setMaxWidth(60);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer(){
            @Override public Component getTableCellRendererComponent(JTable t, Object v,
                    boolean sel, boolean foc, int r, int c){
                Component comp = super.getTableCellRendererComponent(t,v,sel,foc,r,c);
                if(!sel) comp.setBackground(r%2==0?Color.WHITE:new Color(248,248,252));
                ((JLabel)comp).setBorder(new EmptyBorder(0,8,0,8));
                return comp;
            }
        });

        add(new JScrollPane(table), BorderLayout.CENTER);

        // Button actions
        addBtn   .addActionListener(e -> openDialog(null));
        editBtn  .addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row<0){ warn("Select a user to edit."); return; }
            int id = (int)tableModel.getValueAt(row,COL_ID);
            User user = controller.getUserService().getUserById(id);
            if (user != null) {
                openDialog(user);
            }
        });
        deleteBtn.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row<0){ warn("Select a user to delete."); return; }
            int id   = (int)  tableModel.getValueAt(row,COL_ID);
            String nm = (String)tableModel.getValueAt(row,COL_NAME);
            if (JOptionPane.showConfirmDialog(this,"Delete user '"+nm+"'?","Confirm",
                    JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==JOptionPane.YES_OPTION){
//                if (controller.deleteUser(id)) loadData();
                if (controller.getUserService().deleteUser(id));
                else JOptionPane.showMessageDialog(this,"Delete failed.","Error",JOptionPane.ERROR_MESSAGE);
            }
        });

        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void insertUpdate (javax.swing.event.DocumentEvent e){ search(); }
            public void removeUpdate (javax.swing.event.DocumentEvent e){ search(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e){ search(); }
        });
    }

    public void loadData() {
        SwingWorker<List<UserDetails>,Void> w = new SwingWorker<>(){
            @Override protected List<UserDetails> doInBackground(){ return controller.getUserService().getAllProfiles(); }
            @Override protected void done(){
                try{ fillTable(get()); }
                catch(Exception ex){ JOptionPane.showMessageDialog(UserManagementPanel.this,
                    "DB error: "+ex.getMessage(),"Error",JOptionPane.ERROR_MESSAGE); }
            }
        };
        w.execute();
    }

    private void search() {
        String kw = searchField.getText().trim();
        if (kw.isEmpty()) {
            loadData();
            return;
        }
        fillTable(controller.getUserService().searchUsers(kw));
    }

    private void fillTable(List<UserDetails> list) {
        tableModel.setRowCount(0);
        for (UserDetails d : list) {
            User u = controller.getUserService().getUserById(d.getId());
            if (u != null) {
                tableModel.addRow(new Object[]{
                        u.getId(), u.getName(),
                        d.getDepartment()!=null?d.getDepartment():"—",
                        u.getRole(),
                        u.getEmail()!=null?u.getEmail():"—",
                        u.getPhone()!=null?u.getPhone():"—"
                });
            }
        }
    }

    private void openDialog(User existing) {
        AddEditUserDialog dlg;

        if (existing == null) {
            dlg = new AddEditUserDialog(
                    (JFrame) SwingUtilities.getWindowAncestor(this),
                    controller
            );
        } else {
            dlg = new AddEditUserDialog(
                    (JFrame) SwingUtilities.getWindowAncestor(this),
                    controller,
                    existing
            );
        }
        dlg.setVisible(true);
        loadData();   // always refresh
    }

    private void warn(String msg){
        JOptionPane.showMessageDialog(this,msg,"Warning",JOptionPane.WARNING_MESSAGE);
    }
}
