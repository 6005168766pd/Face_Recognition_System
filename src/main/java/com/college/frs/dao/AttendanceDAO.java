package com.college.frs.dao;

import com.college.frs.model.AttendanceRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Data-Access Object for the {@code attendance} table.
 */
public class AttendanceDAO {

    private static final Logger LOG = LoggerFactory.getLogger(AttendanceDAO.class);

    private static final String SELECT_SQL =
            "SELECT a.id, a.user_id, u.name AS user_name, ud.department, " +
                    "       a.check_in, a.check_out, a.date, a.status, a.confidence " +
                    "FROM attendance a " +
                    "JOIN users u ON a.user_id = u.id " +
                    "LEFT JOIN user_details ud ON ud.id = u.id ";

    // ── Write ─────────────────────────────────────────────────

    public int markCheckIn(AttendanceRecord rec) {
        String sql = "INSERT INTO attendance (user_id, check_in, date, status, confidence) " +
                "VALUES (?, ?, ?, ?, ?)";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt      (1, rec.getUserId());
            ps.setTimestamp(2, Timestamp.valueOf(rec.getCheckIn()));
            ps.setDate     (3, Date.valueOf(rec.getDate()));
            ps.setString   (4, rec.getStatus());
            ps.setDouble   (5, rec.getConfidence());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) { rec.setId(rs.getInt(1)); return rec.getId(); }
            }
        } catch (SQLException e) { LOG.error("markCheckIn userId={}", rec.getUserId(), e); }
        return -1;
    }

    public boolean isAlreadyMarkedToday(int userId) {
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT COUNT(*) FROM attendance WHERE user_id=? AND date=CURDATE()")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        } catch (SQLException e) { LOG.error("isAlreadyMarkedToday userId={}", userId, e); }
        return false;
    }

    // ── Read — all ────────────────────────────────────────────

    public List<AttendanceRecord> findAll() {
        return query(SELECT_SQL + "ORDER BY a.date DESC, a.check_in DESC");
    }

    public List<AttendanceRecord> findByDate(LocalDate date) {
        List<AttendanceRecord> list = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     SELECT_SQL + "WHERE a.date=? ORDER BY a.check_in")) {
            ps.setDate(1, Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(map(rs)); }
        } catch (SQLException e) { LOG.error("findByDate date={}", date, e); }
        return list;
    }

    public List<AttendanceRecord> findByUser(int userId) {
        List<AttendanceRecord> list = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     SELECT_SQL + "WHERE a.user_id=? ORDER BY a.date DESC")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(map(rs)); }
        } catch (SQLException e) { LOG.error("findByUser userId={}", userId, e); }
        return list;
    }

    public List<AttendanceRecord> findByDateRange(LocalDate from, LocalDate to) {
        List<AttendanceRecord> list = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     SELECT_SQL + "WHERE a.date BETWEEN ? AND ? ORDER BY a.date DESC")) {
            ps.setDate(1, Date.valueOf(from));
            ps.setDate(2, Date.valueOf(to));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(map(rs)); }
        } catch (SQLException e) { LOG.error("findByDateRange", e); }
        return list;
    }

    // ── Read — department-scoped (for HOD) ────────────────────

    /**
     * Returns attendance for a specific date filtered by department.
     * HOD uses this to see only their department's daily attendance.
     */
    public List<AttendanceRecord> findByDateAndDepartment(LocalDate date, String department) {
        List<AttendanceRecord> list = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     SELECT_SQL + "WHERE a.date=? AND ud.department=? ORDER BY a.check_in")) {
            ps.setDate  (1, Date.valueOf(date));
            ps.setString(2, department);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(map(rs)); }
        } catch (SQLException e) { LOG.error("findByDateAndDepartment", e); }
        return list;
    }

    /**
     * Returns attendance within a date range for a specific department.
     */
//    public List<AttendanceRecord> findByDateRangeAndDepartment(
//            LocalDate from, LocalDate to, String department) {
//        List<AttendanceRecord> list = new ArrayList<>();
//        try (Connection con = DatabaseConnection.getConnection();
//             PreparedStatement ps = con.prepareStatement(
//                     SELECT_SQL + "WHERE a.date BETWEEN ? AND ? AND ud.department=? ORDER BY a.date DESC")) {
//            ps.setDate  (1, Date.valueOf(from));
//            ps.setDate  (2, Date.valueOf(to));
//            ps.setString(3, department);
//            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(map(rs)); }
//        } catch (SQLException e) { LOG.error("findByDateRangeAndDepartment", e); }
//        return list;
//    }

    // ── Stats ─────────────────────────────────────────────────

    public int countAll() {
        try (Connection con = DatabaseConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM attendance")) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { LOG.error("countAll", e); }
        return 0;
    }

    /** Count of users present today in a specific department. */
    public int countPresentTodayByDepartment(String department) {
        String sql = "SELECT COUNT(*) FROM attendance a " +
                "LEFT JOIN user_details ud ON ud.id = a.user_id " +
                "WHERE a.date = CURDATE() AND ud.department=?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, department);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) { LOG.error("countPresentTodayByDepartment dept='{}'", department, e); }
        return 0;
    }

    /** Count of users present today across all departments. */
    public int countPresentToday() {
        try (Connection con = DatabaseConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT COUNT(*) FROM attendance WHERE date=CURDATE()")) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { LOG.error("countPresentToday", e); }
        return 0;
    }

    // ── Helpers ───────────────────────────────────────────────

    private List<AttendanceRecord> query(String sql) {
        List<AttendanceRecord> list = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             Statement st  = con.createStatement();
             ResultSet rs  = st.executeQuery(sql)) {
            while (rs.next()) list.add(map(rs));
        } catch (SQLException e) { LOG.error("query failed: {}", sql, e); }
        return list;
    }
    private AttendanceRecord mapRow(ResultSet rs) throws SQLException {

        AttendanceRecord r = new AttendanceRecord();

        r.setId(rs.getInt("id"));
        r.setUserId(rs.getInt("user_id"));
        // ✅ check_in → LocalDateTime
        if (rs.getTimestamp("check_in") != null) {
            r.setCheckIn(rs.getTimestamp("check_in").toLocalDateTime());
        }

// ✅ check_out → LocalDateTime
        if (rs.getTimestamp("check_out") != null) {
            r.setCheckOut(rs.getTimestamp("check_out").toLocalDateTime());
        }

// ✅ date → LocalDate
        if (rs.getDate("date") != null) {
            r.setDate(rs.getDate("date").toLocalDate());
        }
        r.setStatus(rs.getString("status"));
        r.setConfidence(rs.getDouble("confidence"));

        return r;
    }
    public List<AttendanceRecord> findByDateRangeAndDepartment(
            LocalDate from, LocalDate to, String department) {

        String sql = """
    SELECT a.*, u.name, u.role,
           COALESCE(h.department, f.department, s.department) AS department
    FROM attendance a
    JOIN users u ON a.user_id = u.id
    LEFT JOIN hod_details h ON u.id = h.id
    LEFT JOIN faculty_details f ON u.id = f.id
    LEFT JOIN student_details s ON u.id = s.id
    WHERE COALESCE(h.department, f.department, s.department) = ?
      AND a.date BETWEEN ? AND ?
    ORDER BY a.date DESC
""";

        List<AttendanceRecord> list = new ArrayList<>();

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, department);
            ps.setDate(2, java.sql.Date.valueOf(from));
            ps.setDate(3, java.sql.Date.valueOf(to));

            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                AttendanceRecord r = mapRow(rs);

                // 🔥 extra fields from join
                r.setUserName(rs.getString("name"));
                r.setDepartment(rs.getString("department"));
                r.setRole(rs.getString("role"));

                list.add(r);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        return list;
    }

    private AttendanceRecord map(ResultSet rs) throws SQLException {
        AttendanceRecord r = new AttendanceRecord();
        r.setId        (rs.getInt   ("id"));
        r.setUserId    (rs.getInt   ("user_id"));
        r.setUserName  (rs.getString("user_name"));
        r.setDepartment(rs.getString("department"));
        r.setStatus    (rs.getString("status"));
        r.setConfidence(rs.getDouble("confidence"));
        Date d  = rs.getDate     ("date");    if (d  != null) r.setDate    (d.toLocalDate());
        Timestamp ci = rs.getTimestamp("check_in");  if (ci != null) r.setCheckIn (ci.toLocalDateTime());
        Timestamp co = rs.getTimestamp("check_out"); if (co != null) r.setCheckOut(co.toLocalDateTime());
        return r;
    }
}