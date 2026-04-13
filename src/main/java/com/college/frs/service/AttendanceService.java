package com.college.frs.service;

import com.college.frs.dao.AttendanceDAO;
import com.college.frs.model.AttendanceRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Business-logic layer for attendance.
 *
 * FIX v5.1:
 *  - getAttendanceByDateRange(from, to)              — alias used by AdminDashboard
 *  - getAttendanceByDeptAndDateRange(dept, from, to) — alias used by AdminDashboard
 */
public class AttendanceService {

    private static final Logger    LOG            = LoggerFactory.getLogger(AttendanceService.class);
    private static final LocalTime LATE_THRESHOLD = LocalTime.of(9, 15);
    private final AttendanceDAO dao;

    public AttendanceService() { this.dao = new AttendanceDAO(); }

    public AttendanceRecord markAttendance(int userId, double confidence) {
        if (dao.isAlreadyMarkedToday(userId)) return null;
        String status = LocalTime.now().isAfter(LATE_THRESHOLD) ? "Late" : "Present";
        AttendanceRecord rec = new AttendanceRecord(userId, LocalDate.now(), status, confidence);
        return dao.markCheckIn(rec) > 0 ? rec : null;
    }

    // ── Unrestricted (Admin) ──────────────────────────────────

    public List<AttendanceRecord> getAll()                                 { return dao.findAll(); }
    public List<AttendanceRecord> getByDate(LocalDate d)                   { return dao.findByDate(d); }
    public List<AttendanceRecord> getByUser(int uid)                       { return dao.findByUser(uid); }
    public List<AttendanceRecord> getByDateRange(LocalDate f, LocalDate t) { return dao.findByDateRange(f, t); }
    public int                    getTotalCount()                           { return dao.countAll(); }
    public int                    countPresentToday()                       { return dao.countPresentToday(); }

    /**
     * Alias matching AdminDashboard's call:
     *   attendanceService.getAttendanceByDateRange(from, to)
     */
    public List<AttendanceRecord> getAttendanceByDateRange(LocalDate from, LocalDate to) {
        return dao.findByDateRange(from, to);
    }
    // ── Department-scoped (HOD / Faculty) ────────────────────

    public List<AttendanceRecord> getByDateAndDept(LocalDate d, String dept) {
        return dao.findByDateAndDepartment(d, dept);
    }
    public List<AttendanceRecord> getByDateRangeAndDept(LocalDate f, LocalDate t, String dept) {
        return dao.findByDateRangeAndDepartment(f, t, dept);
    }
    public int countPresentTodayInDept(String dept) {
        return dao.countPresentTodayByDepartment(dept);
    }

    /**
     * Alias matching AdminDashboard's call:
     *   attendanceService.getAttendanceByDeptAndDateRange(dept, from, to)
     * Note: argument order is (dept, from, to) here to match the call site.
     */
//    public List<AttendanceRecord> getAttendanceByDeptAndDateRange(
//            String dept, LocalDate from, LocalDate to) {
//        return dao.findByDateRangeAndDepartment(from, to, dept);
//    }
    public List<AttendanceRecord> getAttendanceByDeptAndDateRange(
            String dept, LocalDate from, LocalDate to) {

        return dao.findByDateRangeAndDepartment(from, to, dept);
    }
}