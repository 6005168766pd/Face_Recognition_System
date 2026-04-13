package com.college.frs.model;

/**
 * UserDetails — v5.2
 *
 * Unified detail model covering all four role-specific tables:
 *
 *   student_details  → rollNumber, department, year, section,
 *                       address, fatherName, dateOfBirth, profileImage, notes
 *
 *   faculty_details  → employeeId, department, qualification,
 *                       specialization, joiningDate, dateOfBirth,
 *                       address, profileImage, notes
 *
 *   hod_details      → employeeId, department, qualification,
 *                       joiningDate, dateOfBirth, address, profileImage, notes
 *
 *   admin_details    → employeeId, address, profileImage, notes
 *
 * All fields are nullable; the DAO writes only the columns that belong
 * to the matching role-specific table.
 *
 * The v_user_profiles view surfaces every field through a single SELECT,
 * so this class is also used when reading via that view.
 */
public class UserDetails {

    // ── PK (FK → users.id, same value) ───────────────────────────────────────
    private int id;

    // ── Shared across multiple roles ──────────────────────────────────────────
    /** Faculty / HOD / Admin employee ID */
    private String employeeId;

    /** Student / Faculty / HOD department */
    private String department;

    /** Faculty / HOD qualification (e.g. M.Tech, Ph.D.) */
    private String qualification;

    /** Shared across all roles */
    private String address;

    /** Shared across all roles */
    private String dateOfBirth;

    /** Shared across all roles */
    private String profileImage;

    /** Shared across all roles */
    private String notes;

    // ── Student-only ──────────────────────────────────────────────────────────
    /** e.g. CS2021001 */
    private String rollNumber;

    /** e.g. "1st" / "2nd" / "3rd" / "4th" */
    private String year;

    /** e.g. "A" / "B" */
    private String section;

    /** Student's father name */
    private String fatherName;

    // ── Faculty-only ──────────────────────────────────────────────────────────
    /** e.g. "Distributed Systems", "Machine Learning" */
    private String specialization;

    // ── Faculty / HOD ─────────────────────────────────────────────────────────
    /** ISO date string or human-readable date */
    private String joiningDate;

    // ═════════════════════════════════════════════════════════════════════════
    //  Constructors
    // ═════════════════════════════════════════════════════════════════════════

    public UserDetails() {}

    /**
     * Convenience constructor for the v_user_profiles view result set.
     * Column order must match the view's SELECT clause exactly.
     */
    public UserDetails(int id,
                       String employeeId,
                       String department,
                       String qualification,
                       String rollNumber,
                       String year,
                       String section,
                       String specialization,
                       String joiningDate,
                       String dateOfBirth,
                       String address,
                       String fatherName,
                       String notes,
                       String profileImage) {
        this.id             = id;
        this.employeeId     = employeeId;
        this.department     = department;
        this.qualification  = qualification;
        this.rollNumber     = rollNumber;
        this.year           = year;
        this.section        = section;
        this.specialization = specialization;
        this.joiningDate    = joiningDate;
        this.dateOfBirth    = dateOfBirth;
        this.address        = address;
        this.fatherName     = fatherName;
        this.notes          = notes;
        this.profileImage   = profileImage;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Getters & Setters
    // ═════════════════════════════════════════════════════════════════════════

    public int getId()                     { return id; }
    public void setId(int id)              { this.id = id; }

    public String getEmployeeId()          { return employeeId; }
    public void setEmployeeId(String v)    { this.employeeId = v; }

    public String getDepartment()          { return department; }
    public void setDepartment(String v)    { this.department = v; }

    public String getQualification()       { return qualification; }
    public void setQualification(String v) { this.qualification = v; }

    public String getAddress()             { return address; }
    public void setAddress(String v)       { this.address = v; }

    public String getDateOfBirth()         { return dateOfBirth; }
    public void setDateOfBirth(String v)   { this.dateOfBirth = v; }

    public String getProfileImage()        { return profileImage; }
    public void setProfileImage(String v)  { this.profileImage = v; }

    public String getNotes()               { return notes; }
    public void setNotes(String v)         { this.notes = v; }

    // Student-only
    public String getRollNumber()          { return rollNumber; }
    public void setRollNumber(String v)    { this.rollNumber = v; }

    public String getYear()                { return year; }
    public void setYear(String v)          { this.year = v; }

    public String getSection()             { return section; }
    public void setSection(String v)       { this.section = v; }

    public String getFatherName()          { return fatherName; }
    public void setFatherName(String v)    { this.fatherName = v; }

    // Faculty-only
    public String getSpecialization()      { return specialization; }
    public void setSpecialization(String v){ this.specialization = v; }

    // Faculty / HOD
    public String getJoiningDate()         { return joiningDate; }
    public void setJoiningDate(String v)   { this.joiningDate = v; }

    // ═════════════════════════════════════════════════════════════════════════
    //  Utility
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Returns true if this object has any non-trivial data worth persisting.
     * Used by the DAO to skip an unnecessary INSERT/UPDATE.
     */
    public boolean hasContent() {
        return anyNonBlank(employeeId, department, qualification, address,
                dateOfBirth, rollNumber, year, section, fatherName,
                specialization, joiningDate, notes, profileImage);
    }

    private boolean anyNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return true;
        return false;
    }

    private String nvl(String s) { return s != null ? s : ""; }

    @Override
    public String toString() {
        return "UserDetails{id=" + id
                + ", role-fields: dept=" + nvl(department)
                + ", empId=" + nvl(employeeId)
                + ", roll=" + nvl(rollNumber)
                + ", year=" + nvl(year) + "}";
    }
}