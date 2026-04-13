package com.college.frs.model;

import java.time.LocalDateTime;

/**
 * UserProfile — v5.2  (read-only JOIN DTO)
 *
 * Built from the v_user_profiles view + the attendance tables by
 * UserService.getProfileById().
 *
 * Every field from UserDetails is exposed here so dashboards can read
 * a single object instead of making two separate service calls.
 *
 * Construction: use the static from() factory — never call setters
 * from outside UserService.
 */
public class UserProfile {

    // ── Core user ─────────────────────────────────────────────────────────────
    private int           id;
    private String        name;
    private String        gender;
    private String        email;
    private String        phone;
    private String        role;

    // ── Shared detail fields ──────────────────────────────────────────────────
    private String        employeeId;
    private String        department;
    private String        qualification;
    private String        address;
    private String        dateOfBirth;
    private String        profileImage;
    private String        notes;

    // ── Student-only ──────────────────────────────────────────────────────────
    private String        rollNumber;
    private String        year;
    private String        section;
    private String        fatherName;

    // ── Faculty-only ──────────────────────────────────────────────────────────
    private String        specialization;

    // ── Faculty / HOD ─────────────────────────────────────────────────────────
    private String        joiningDate;

    // ── Attendance context (populated live from attendance table) ─────────────
    private String        attendanceStatus;    // "Present" / "Late" / "Absent"
    private LocalDateTime checkIn;
    private double        confidence;

    // ═════════════════════════════════════════════════════════════════════════
    //  Static factory
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Builds a UserProfile from a User + UserDetails pair.
     * Attendance fields default to "—" / null / 0 until populated separately.
     */
    public static UserProfile from(User user, UserDetails details) {
        UserProfile p = new UserProfile();
        p.id       = user.getId();
        p.name     = user.getName();
        p.gender   = user.getGender();
        p.email    = user.getEmail();
        p.phone    = user.getPhone();
        p.role     = user.getRole();

        if (details != null) {
            p.employeeId     = details.getEmployeeId();
            p.department     = details.getDepartment();
            p.qualification  = details.getQualification();
            p.address        = details.getAddress();
            p.dateOfBirth    = details.getDateOfBirth();
            p.profileImage   = details.getProfileImage();
            p.notes          = details.getNotes();
            p.rollNumber     = details.getRollNumber();
            p.year           = details.getYear();
            p.section        = details.getSection();
            p.fatherName     = details.getFatherName();
            p.specialization = details.getSpecialization();
            p.joiningDate    = details.getJoiningDate();
        }
        return p;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Getters  (read-only outside this package)
    // ═════════════════════════════════════════════════════════════════════════

    public int           getId()              { return id; }
    public String        getName()            { return name; }
    public String        getGender()          { return gender; }
    public String        getEmail()           { return email; }
    public String        getPhone()           { return phone; }
    public String        getRole()            { return role; }

    public String        getEmployeeId()      { return employeeId; }
    public String        getDepartment()      { return department; }
    public String        getQualification()   { return qualification; }
    public String        getAddress()         { return address; }
    public String        getDateOfBirth()     { return dateOfBirth; }
    public String        getProfileImage()    { return profileImage; }
    public String        getNotes()           { return notes; }

    public String        getRollNumber()      { return rollNumber; }
    public String        getYear()            { return year; }
    public String        getSection()         { return section; }
    public String        getFatherName()      { return fatherName; }

    public String        getSpecialization()  { return specialization; }
    public String        getJoiningDate()     { return joiningDate; }

    public String        getAttendanceStatus(){ return attendanceStatus; }
    public LocalDateTime getCheckIn()         { return checkIn; }
    public double        getConfidence()      { return confidence; }

    // ═════════════════════════════════════════════════════════════════════════
    //  Package-level setters (only UserService should call these)
    // ═════════════════════════════════════════════════════════════════════════

    public void setAttendanceStatus(String v) { this.attendanceStatus = v; }
    public void setCheckIn(LocalDateTime v)   { this.checkIn = v; }
    public void setConfidence(double v)       { this.confidence = v; }

    // ═════════════════════════════════════════════════════════════════════════
    //  Utility
    // ═════════════════════════════════════════════════════════════════════════

    public boolean isStudent() { return "Student".equalsIgnoreCase(role); }
    public boolean isFaculty() { return "Faculty".equalsIgnoreCase(role); }
    public boolean isHOD()     { return "HOD".equalsIgnoreCase(role); }
    public boolean isAdmin()   { return "Admin".equalsIgnoreCase(role); }

    @Override
    public String toString() {
        return "UserProfile{id=" + id + ", name='" + name + "', role=" + role
                + ", dept=" + department + "}";
    }
}