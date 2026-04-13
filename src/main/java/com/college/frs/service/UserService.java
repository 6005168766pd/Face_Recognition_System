package com.college.frs.service;

import com.college.frs.dao.AttendanceDAO;
import com.college.frs.dao.DatabaseConnection;
import com.college.frs.dao.UserDAO;
import com.college.frs.model.AttendanceRecord;
import com.college.frs.model.User;
import com.college.frs.model.UserDetails;
import com.college.frs.model.UserProfile;
import com.college.frs.utils.AppLogger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * UserService — v5.2
 *
 * Orchestrates UserDAO + AttendanceDAO.
 * No face recognition logic lives here.
 *
 * Key changes from v5.0:
 *  - registerUser / updateUser now call upsertDetails(userId, role, details)
 *    so the DAO can route to the correct role table automatically.
 *  - getProfileById returns a fully hydrated UserProfile (attendance included).
 *  - getUsersByDepartment delegates to UserDAO.findByDepartment().
 *  - nextFaceId() exposed for AddEditUserDialog.
 */
public class UserService {

    private static final Logger LOG = LoggerFactory.getLogger(UserService.class);

    private final UserDAO       userDAO;
    private final AttendanceDAO attendanceDAO;

    public UserService(UserDAO userDAO, AttendanceDAO attendanceDAO) {
        this.userDAO       = userDAO;
        this.attendanceDAO = attendanceDAO;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Registration & Edit
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Registers a new user + their role-specific details.
     *
     * Steps:
     *  1. INSERT into users → obtain generated id
     *  2. UPSERT into the correct role detail table
     *
     * @param user      populated User (id will be set after insert)
     * @param details   role-specific details (may be null for Admin with no extras)
     * @param faceId    LBPH label assigned by AddEditUserDialog
     * @return new user id, or -1 on failure
     */
    public int registerUser(User user, UserDetails details, int faceId) {
        user.setFaceId(faceId);
        int newId = userDAO.insert(user);
        if (newId < 1) {
            AppLogger.logError("registerUser: insert failed for " + user.getName(), null);
            return -1;
        }
        if (details != null) {
            details.setId(newId);
            boolean ok = userDAO.upsertDetails(newId, user.getRole(), details);
            if (!ok) LOG.warn("registerUser: details upsert failed for userId={}", newId);
        }
        return newId;
    }

    /**
     * Updates an existing user row + their role-specific details.
     * If the role changed (e.g. Student → Faculty), the old detail row is
     * left in place (orphaned but harmless — the view picks the correct table
     * via role JOIN condition).  A future cleanup utility can remove stale rows.
     *
     * @return true if both updates succeeded (or if details was null)
     */
    public boolean updateUser(User user, UserDetails details) {
        boolean userOk = userDAO.update(user);
        if (!userOk) {
            AppLogger.logError("updateUser: update failed for userId=" + user.getId(), null);
            return false;
        }
        if (details != null) {
            details.setId(user.getId());
            boolean detOk = userDAO.upsertDetails(user.getId(), user.getRole(), details);
            if (!detOk) LOG.warn("updateUser: details upsert failed for userId={}", user.getId());
            return detOk;
        }
        return true;
    }

    /** Hard-deletes a user (CASCADE removes all detail + attendance rows). */
    public boolean deleteUser(int userId) {
        return userDAO.delete(userId);
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Queries
    // ═════════════════════════════════════════════════════════════════════════

    /** All users ordered by name. */
    public List<User> getAllUsers() {
        return userDAO.findAllUsers();
    }
    public User getUserByNameAndPin(String name, String pin) {
        String sql = "SELECT * FROM users WHERE name = ? AND pin = ?";

        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, name);
            ps.setString(2, pin);

            ResultSet rs = ps.executeQuery();

            if (rs.next()) {
                User user = new User();
                user.setId(rs.getInt("id"));
                user.setName(rs.getString("name"));
                user.setRole(rs.getString("role"));
                user.setFaceId(rs.getInt("face_id"));
                user.setPin(rs.getString("pin"));
                return user;
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }
    /** All users enriched with department + employee_id for table display. */
    public List<User> getAllUsersWithProfile() {
        return userDAO.findAllWithProfile();
    }

    /** Single user by id. Returns null if not found. */
    public User getUserById(int id) {
        return userDAO.findById(id).orElse(null);
    }

    /** All users with a given role. */
    public List<User> getUsersByRole(String role) {
        return userDAO.findByRole(role);
    }
    public User getUserByPin(String pin) {
        String sql = "SELECT * FROM users WHERE pin = ?";

        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, pin);
            ResultSet rs = ps.executeQuery();

            if (rs.next()) {
                User user = new User();
                user.setId(rs.getInt("id"));
                user.setName(rs.getString("name"));
                user.setRole(rs.getString("role"));
                user.setFaceId(rs.getInt("face_id"));
                user.setPin(rs.getString("pin"));

                return user;
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }
    /** All users in a department (Faculty + Students + HOD). */
    public List<User> getUsersByDepartment(String department) {
        return userDAO.findByDepartment(department);
    }

    /** User whose LBPH face_id matches. Returns null if not found. */
    public User getUserByFaceId(int faceId) {
        return userDAO.findByFaceId(faceId);
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Profile (User + Details + Attendance)
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Returns a fully hydrated UserProfile for a user.
     *
     * Attendance fields (status, checkIn, confidence) are populated from
     * today's attendance record if one exists.
     *
     * @return Optional.empty() if the user doesn't exist
     */
    public Optional<UserProfile> getProfileById(int userId) {
        Optional<User> userOpt = userDAO.findById(userId);
        if (userOpt.isEmpty()) return Optional.empty();

        User        user    = userOpt.get();
        UserDetails details = userDAO.getProfileById(userId).orElse(null);
        UserProfile profile = UserProfile.from(user, details);

        // Attach today's attendance if available
        attachTodayAttendance(profile, userId);
        return Optional.of(profile);
    }

    /**
     * Same as getProfileById but throws if the user doesn't exist.
     * Convenience for callers that have already validated the id.
     */
    public UserProfile getProfileByIdOrThrow(int userId) {
        return getProfileById(userId)
                .orElseThrow(() -> new IllegalArgumentException("No user with id=" + userId));
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Face ID
    // ═════════════════════════════════════════════════════════════════════════

    /** Next available LBPH label (MAX(face_id) + 1). */
    public int nextFaceId() {
        return userDAO.nextFaceId();
    }
    public List<UserDetails> getAllProfiles() {
        List<User> users = userDAO.findAllWithProfile();

        return users.stream().map(u -> {
            UserDetails d = new UserDetails();
            d.setId(u.getId());
            d.setDepartment(u.getDepartment());
            d.setEmployeeId(u.getEmployeeId());
            return d;
        }).toList();
    }
    public List<UserDetails> searchUsers(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return getAllProfiles();
        }

        String kw = keyword.toLowerCase();

        return getAllProfiles().stream()
                .filter(d ->
                        (d.getDepartment() != null && d.getDepartment().toLowerCase().contains(kw)) ||
                                String.valueOf(d.getId()).contains(kw)
                )
                .toList();
    }
    // ═════════════════════════════════════════════════════════════════════════
    //  Private helpers
    // ═════════════════════════════════════════════════════════════════════════

    private void attachTodayAttendance(UserProfile profile, int userId) {
        try {
            // AttendanceDAO has findByUser(int) — filter to today client-side
            List<AttendanceRecord> records = attendanceDAO.findByUser(userId);
            LocalDate today = LocalDate.now();
            AttendanceRecord todayRec = records.stream()
                    .filter(r -> today.equals(r.getDate()))
                    .findFirst()
                    .orElse(null);
            if (todayRec != null) {
                profile.setAttendanceStatus(todayRec.getStatus());
                profile.setCheckIn(todayRec.getCheckIn());
                profile.setConfidence(todayRec.getConfidence());
            } else {
                profile.setAttendanceStatus("Absent");
            }
        } catch (Exception e) {
            LOG.warn("attachTodayAttendance: could not load attendance for userId={}", userId, e);
            profile.setAttendanceStatus("—");
        }
    }
}