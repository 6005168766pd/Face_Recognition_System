package com.college.frs.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Represents a single attendance event captured via face recognition.
 * Maps to the {@code attendance} table.
 *
 * getCheckIn()    → LocalDateTime  (what DashboardPanel and AttendancePanel call)
 * getDepartment() → String         (what AttendancePanel calls)
 * getConfidence() → double         (LBPH recognition distance)
 */
public class AttendanceRecord {

    private int           id;
    private int           userId;
    private String        userName;       // from JOIN with users
    private String        department;     // from JOIN with user_details
    private LocalDateTime checkIn;
    private LocalDateTime checkOut;
    private LocalDate     date;
    private String        status;         // Present / Late / Absent
    private double        confidence;
    private String role;
    // ── Constructors ──────────────────────────────────────────

    public AttendanceRecord() {}

    /** Convenience constructor used by AttendanceService.markAttendance(). */
    public AttendanceRecord(int userId, LocalDate date, String status, double confidence) {
        this.userId     = userId;
        this.date       = date;
        this.status     = status;
        this.confidence = confidence;
        this.checkIn    = LocalDateTime.now();
    }

    // ── Getters ───────────────────────────────────────────────

    public int           getId()           { return id;           }
    public int           getUserId()       { return userId;       }
    public String        getUserName()     { return userName;     }
    public String        getDepartment()   { return department;   }
    public LocalDateTime getCheckIn()      { return checkIn;      }
    public LocalDateTime getCheckOut()     { return checkOut;     }
    public LocalDate     getDate()         { return date;         }
    public String        getStatus()       { return status;       }
    public double        getConfidence()   { return confidence;   }
    public String getRole() {
        return role;
    }

    // ── Setters ───────────────────────────────────────────────

    public void setId(int id)                       { this.id         = id;         }
    public void setUserId(int userId)               { this.userId     = userId;     }
    public void setUserName(String userName)        { this.userName   = userName;   }
    public void setDepartment(String department)    { this.department = department; }
    public void setCheckIn(LocalDateTime checkIn)   { this.checkIn    = checkIn;    }
    public void setCheckOut(LocalDateTime checkOut) { this.checkOut   = checkOut;   }
    public void setDate(LocalDate date)             { this.date       = date;       }
    public void setStatus(String status)            { this.status     = status;     }
    public void setConfidence(double confidence)    { this.confidence = confidence; }
    public void setRole(String role) {
        this.role = role;
    }
    @Override
    public String toString() {
        return String.format("AttendanceRecord{userId=%d, date=%s, status='%s', confidence=%.1f}",
                userId, date, status, confidence);
    }
}