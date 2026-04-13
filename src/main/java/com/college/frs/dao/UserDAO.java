package com.college.frs.dao;

import com.college.frs.model.User;
import com.college.frs.model.UserDetails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * UserDAO — v5.2
 *
 * Schema: face_recognition_v2
 *
 * Reads  → v_user_profiles  (flat view joining all role tables)
 * Writes → users + the correct role-specific detail table:
 *            Student → student_details
 *            Faculty → faculty_details
 *            HOD     → hod_details
 *            Admin   → admin_details
 *
 * Public API (unchanged from v5.0 so callers need no edits):
 *   findAllUsers()
 *   findById(int)
 *   findByRole(String)
 *   findByDepartment(String)
 *   findByFaceId(int)
 *   insert(User)               → returns new id
 *   update(User)               → returns success
 *   delete(int)
 *   upsertDetails(int, String role, UserDetails)
 *   getProfileById(int)        → Optional<UserDetails>
 *   nextFaceId()
 *   isAlreadyRegistered(String email)
 */
public class UserDAO {

    private static final Logger LOG = LoggerFactory.getLogger(UserDAO.class);

    // ═════════════════════════════════════════════════════════════════════════
    //  READ — users table
    // ═════════════════════════════════════════════════════════════════════════

    /** All users (no detail join). */
    public List<User> findAllUsers() {
        List<User> list = new ArrayList<>();
        String sql = "SELECT id, name, gender, email, phone, role, face_id, pin, created_at "
                + "FROM users ORDER BY name";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapUser(rs));
        } catch (SQLException e) {
            LOG.error("findAllUsers", e);
        }
        return list;
    }

    /** Single user by primary key. */
    public Optional<User> findById(int id) {
        String sql = "SELECT id, name, gender, email, phone, role, face_id, pin, created_at "
                + "FROM users WHERE id = ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapUser(rs));
            }
        } catch (SQLException e) {
            LOG.error("findById id=" + id, e);
        }
        return Optional.empty();
    }

    /** All users with a given role (case-insensitive). */
    public List<User> findByRole(String role) {
        List<User> list = new ArrayList<>();
        String sql = "SELECT id, name, gender, email, phone, role, face_id, pin, created_at "
                + "FROM users WHERE role = ? ORDER BY name";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapUser(rs));
            }
        } catch (SQLException e) {
            LOG.error("findByRole role=" + role, e);
        }
        return list;
    }

    /**
     * All users whose department matches (case-sensitive, mirrors DB collation).
     * Reads department from the v_user_profiles view to avoid four separate JOINs.
     */
    public List<User> findByDepartment(String department) {
        List<User> list = new ArrayList<>();
        String sql = "SELECT u.id, u.name, u.gender, u.email, u.phone, "
                + "       u.role, u.face_id, u.pin, u.created_at "
                + "FROM users u "
                + "JOIN v_user_profiles v ON v.id = u.id "
                + "WHERE v.department = ? "
                + "ORDER BY u.role, u.name";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, department);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapUser(rs));
            }
        } catch (SQLException e) {
            LOG.error("findByDepartment dept=" + department, e);
        }
        return list;
    }

    /** Lookup by LBPH face label. Returns null if not found. */
    public User findByFaceId(int faceId) {
        String sql = "SELECT id, name, gender, email, phone, role, face_id, pin, created_at "
                + "FROM users WHERE face_id = ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, faceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapUser(rs);
            }
        } catch (SQLException e) {
            LOG.error("findByFaceId faceId=" + faceId, e);
        }
        return null;
    }

    /** True if an account with this email already exists. */
    public boolean isAlreadyRegistered(String email) {
        if (email == null || email.isBlank()) return false;
        String sql = "SELECT 1 FROM users WHERE email = ? LIMIT 1";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            LOG.error("isAlreadyRegistered email=" + email, e);
        }
        return false;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  READ — v_user_profiles view (flat detail join)
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Returns the full UserDetails for one user via the v_user_profiles view.
     * Columns in the view are:
     *   id, name, gender, email, phone, role, face_id, pin, created_at,
     *   department, employee_id, qualification, roll_number, year, section,
     *   specialization, joining_date, date_of_birth, address, father_name,
     *   notes, profile_image
     */
    public Optional<UserDetails> getProfileById(int userId) {
        String sql = "SELECT id, employee_id, department, qualification, "
                + "       roll_number, year, section, specialization, "
                + "       joining_date, date_of_birth, address, "
                + "       father_name, notes, profile_image "
                + "FROM v_user_profiles WHERE id = ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(mapDetails(rs));
            }
        } catch (SQLException e) {
            LOG.error("getProfileById userId=" + userId, e);
        }
        return Optional.empty();
    }

    /**
     * All users enriched with their detail fields (for admin user-management tables).
     * Each row is a User with extra fields accessible only in UserProfile — call
     * getProfileById() separately if you need the full UserDetails.
     */
    public List<User> findAllWithProfile() {
        List<User> list = new ArrayList<>();
        String sql = "SELECT u.id, u.name, u.gender, u.email, u.phone, "
                + "       u.role, u.face_id, u.pin, u.created_at, "
                + "       v.department, v.employee_id "
                + "FROM users u "
                + "JOIN v_user_profiles v ON v.id = u.id "
                + "ORDER BY u.role, u.name";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                User u = mapUser(rs);
                // Attach lightweight extras for display
                u.setDepartment(rs.getString("department"));
                u.setEmployeeId(rs.getString("employee_id"));
                list.add(u);
            }
        } catch (SQLException e) {
            LOG.error("findAllWithProfile", e);
        }
        return list;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  WRITE — users table
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Inserts a new user row.
     * @return generated id, or -1 on failure.
     */
    public int insert(User user) {
        String sql = "INSERT INTO users (name, gender, email, phone, role, face_id, pin) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getName());
            ps.setString(2, user.getGender());
            ps.setString(3, user.getEmail());
            ps.setString(4, user.getPhone());
            ps.setString(5, user.getRole());
            setNullableInt(ps, 6, user.getFaceId());
            ps.setString(7, user.getPin() != null ? user.getPin() : "0000");
            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) return keys.getInt(1);
                }
            }
        } catch (SQLException e) {
            LOG.error("insert user=" + user.getName(), e);
        }
        return -1;
    }

    /**
     * Updates an existing users row.
     * @return true on success.
     */
    public boolean update(User user) {
        String sql = "UPDATE users SET name=?, gender=?, email=?, phone=?, "
                + "role=?, face_id=?, pin=? WHERE id=?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, user.getName());
            ps.setString(2, user.getGender());
            ps.setString(3, user.getEmail());
            ps.setString(4, user.getPhone());
            ps.setString(5, user.getRole());
            setNullableInt(ps, 6, user.getFaceId());
            ps.setString(7, user.getPin() != null ? user.getPin() : "0000");
            ps.setInt(8, user.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            LOG.error("update userId=" + user.getId(), e);
        }
        return false;
    }

    /** Hard-deletes a user and all related rows (CASCADE handles detail tables + attendance). */
    public boolean delete(int id) {
        String sql = "DELETE FROM users WHERE id = ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            LOG.error("delete userId=" + id, e);
        }
        return false;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  WRITE — role-specific detail tables  (INSERT … ON DUPLICATE KEY UPDATE)
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Upserts the detail row for the given user into the correct role table.
     *
     * Called after insert() or update() with the same role string that was
     * persisted in users.role.
     *
     * Role routing:
     *   "Student" → student_details
     *   "Faculty" → faculty_details
     *   "HOD"     → hod_details
     *   "Admin"   → admin_details
     *
     * @param userId  PK from users table
     * @param role    role string (must match the roles above exactly)
     * @param details populated UserDetails; null fields are stored as NULL
     * @return true on success
     */
    public boolean upsertDetails(int userId, String role, UserDetails details) {
        if (details == null) return true;           // nothing to persist
        return switch (role) {
            case "Student" -> upsertStudentDetails(userId, details);
            case "Faculty" -> upsertFacultyDetails(userId, details);
            case "HOD"     -> upsertHODDetails(userId, details);
            case "Admin"   -> upsertAdminDetails(userId, details);
            default -> {
                LOG.warn("upsertDetails: unknown role '" + role
                        + "' for userId=" + userId + " — no detail row written");
                yield false;
            }
        };
    }

    // ── student_details ───────────────────────────────────────────────────────

    private boolean upsertStudentDetails(int userId, UserDetails d) {
        String sql = """
            INSERT INTO student_details
                (id, roll_number, department, year, section,
                 address, father_name, date_of_birth, profile_image, notes)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                roll_number   = VALUES(roll_number),
                department    = VALUES(department),
                year          = VALUES(year),
                section       = VALUES(section),
                address       = VALUES(address),
                father_name   = VALUES(father_name),
                date_of_birth = VALUES(date_of_birth),
                profile_image = VALUES(profile_image),
                notes         = VALUES(notes)
            """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, d.getRollNumber());
            ps.setString(3, d.getDepartment());
            ps.setString(4, d.getYear());
            ps.setString(5, d.getSection());
            ps.setString(6, d.getAddress());
            ps.setString(7, d.getFatherName());
            ps.setString(8, d.getDateOfBirth());
            ps.setString(9, d.getProfileImage());
            ps.setString(10, d.getNotes());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            LOG.error("upsertStudentDetails userId=" + userId, e);
        }
        return false;
    }

    // ── faculty_details ───────────────────────────────────────────────────────

    private boolean upsertFacultyDetails(int userId, UserDetails d) {
        String sql = """
            INSERT INTO faculty_details
                (id, employee_id, department, qualification, specialization,
                 joining_date, date_of_birth, address, profile_image, notes)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                employee_id    = VALUES(employee_id),
                department     = VALUES(department),
                qualification  = VALUES(qualification),
                specialization = VALUES(specialization),
                joining_date   = VALUES(joining_date),
                date_of_birth  = VALUES(date_of_birth),
                address        = VALUES(address),
                profile_image  = VALUES(profile_image),
                notes          = VALUES(notes)
            """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, d.getEmployeeId());
            ps.setString(3, d.getDepartment());
            ps.setString(4, d.getQualification());
            ps.setString(5, d.getSpecialization());
            ps.setString(6, d.getJoiningDate());
            ps.setString(7, d.getDateOfBirth());
            ps.setString(8, d.getAddress());
            ps.setString(9, d.getProfileImage());
            ps.setString(10, d.getNotes());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            LOG.error("upsertFacultyDetails userId=" + userId, e);
        }
        return false;
    }

    // ── hod_details ───────────────────────────────────────────────────────────

    private boolean upsertHODDetails(int userId, UserDetails d) {
        String sql = """
            INSERT INTO hod_details
                (id, employee_id, department, qualification,
                 joining_date, date_of_birth, address, profile_image, notes)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                employee_id   = VALUES(employee_id),
                department    = VALUES(department),
                qualification = VALUES(qualification),
                joining_date  = VALUES(joining_date),
                date_of_birth = VALUES(date_of_birth),
                address       = VALUES(address),
                profile_image = VALUES(profile_image),
                notes         = VALUES(notes)
            """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, d.getEmployeeId());
            ps.setString(3, d.getDepartment());
            ps.setString(4, d.getQualification());
            ps.setString(5, d.getJoiningDate());
            ps.setString(6, d.getDateOfBirth());
            ps.setString(7, d.getAddress());
            ps.setString(8, d.getProfileImage());
            ps.setString(9, d.getNotes());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            LOG.error("upsertHODDetails userId=" + userId, e);
        }
        return false;
    }

    // ── admin_details ─────────────────────────────────────────────────────────

    private boolean upsertAdminDetails(int userId, UserDetails d) {
        String sql = """
            INSERT INTO admin_details
                (id, employee_id, address, profile_image, notes)
            VALUES (?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                employee_id   = VALUES(employee_id),
                address       = VALUES(address),
                profile_image = VALUES(profile_image),
                notes         = VALUES(notes)
            """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, d.getEmployeeId());
            ps.setString(3, d.getAddress());
            ps.setString(4, d.getProfileImage());
            ps.setString(5, d.getNotes());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            LOG.error("upsertAdminDetails userId=" + userId, e);
        }
        return false;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  UTILITY
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Returns the next available face_id by finding MAX(face_id) + 1.
     * Thread-safe only within a single JVM process (adequate for a kiosk app).
     * Returns 1 if no users have a face_id yet.
     */
    public int nextFaceId() {
        String sql = "SELECT COALESCE(MAX(face_id), 0) + 1 FROM users";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            LOG.error("nextFaceId", e);
        }
        return 1;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  PRIVATE MAPPERS
    // ═════════════════════════════════════════════════════════════════════════

    /** Maps a ResultSet row to a User. Expects the standard users columns. */
    private User mapUser(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId       (rs.getInt("id"));
        u.setName     (rs.getString("name"));
        u.setGender   (rs.getString("gender"));
        u.setEmail    (rs.getString("email"));
        u.setPhone    (rs.getString("phone"));
        u.setRole     (rs.getString("role"));
        u.setPin      (rs.getString("pin"));
        int faceId = rs.getInt("face_id");
        if (!rs.wasNull()) u.setFaceId(faceId);

        // Attach lightweight profile extras if present in the result set
        try { u.setDepartment(rs.getString("department")); } catch (SQLException ignored) {}
        try { u.setEmployeeId(rs.getString("employee_id")); } catch (SQLException ignored) {}
        return u;
    }

    /**
     * Maps a result set from the v_user_profiles view (or the getProfileById query)
     * to a UserDetails object.
     */
    private UserDetails mapDetails(ResultSet rs) throws SQLException {
        return new UserDetails(
                rs.getInt   ("id"),
                rs.getString("employee_id"),
                rs.getString("department"),
                rs.getString("qualification"),
                rs.getString("roll_number"),
                rs.getString("year"),
                rs.getString("section"),
                rs.getString("specialization"),
                rs.getString("joining_date"),
                rs.getString("date_of_birth"),
                rs.getString("address"),
                rs.getString("father_name"),
                rs.getString("notes"),
                rs.getString("profile_image")
        );
    }

    /** Sets an int parameter or SQL NULL if value is ≤ 0. */
    private void setNullableInt(PreparedStatement ps, int paramIndex, int value)
            throws SQLException {
        if (value > 0) ps.setInt(paramIndex, value);
        else           ps.setNull(paramIndex, Types.INTEGER);
    }
}