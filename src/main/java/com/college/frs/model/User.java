package com.college.frs.model;

import java.time.LocalDateTime;

/**
 * Model representing a row in the {@code users} table.
 *
 * {@code faceId} is the numeric LBPH label stored alongside training samples
 * and used to look up the user after recognition.
 *
 * {@code department} and {@code employeeId} are denormalised from
 * {@code user_details} for convenience in dashboard queries.
 */
public class User {

    private int           id;
    private String        name;
    private String        gender;
    private String        email;
    private String        phone;
    private String        role;           // Admin | Faculty | HOD | Student
    private int           faceId;         // LBPH numeric label
    private String        pin;            // 4-digit PIN second factor
    private String        profileImage;
    private String        department;     // denormalised from user_details
    private String        employeeId;     // denormalised from user_details
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // ── Constructors ──────────────────────────────────────────

    public User() {}

    public User(String name, String gender, String email, String phone, String role) {
        this.name   = name;
        this.gender = gender;
        this.email  = email;
        this.phone  = phone;
        this.role   = role;
    }

    public User(int id, String name, String gender, String email,
                String phone, String role, int faceId) {
        this.id     = id;
        this.name   = name;
        this.gender = gender;
        this.email  = email;
        this.phone  = phone;
        this.role   = role;
        this.faceId = faceId;
    }

    // ── Getters ───────────────────────────────────────────────

    public int           getId()           { return id;           }
    public String        getName()         { return name;         }
    public String        getGender()       { return gender;       }
    public String        getEmail()        { return email;        }
    public String        getPhone()        { return phone;        }
    public String        getRole()         { return role;         }
    public int           getFaceId()       { return faceId;       }
    public String        getPin()          { return pin;          }
    public String        getProfileImage() { return profileImage; }
    public String        getDepartment()   { return department;   }
    public String        getEmployeeId()   { return employeeId;   }
    public LocalDateTime getCreatedAt()    { return createdAt;    }
    public LocalDateTime getUpdatedAt()    { return updatedAt;    }

    // ── Setters ───────────────────────────────────────────────

    public void setId(int id)                        { this.id           = id;           }
    public void setName(String name)                 { this.name         = name;         }
    public void setGender(String gender)             { this.gender       = gender;       }
    public void setEmail(String email)               { this.email        = email;        }
    public void setPhone(String phone)               { this.phone        = phone;        }
    public void setRole(String role)                 { this.role         = role;         }
    public void setFaceId(int faceId)                { this.faceId       = faceId;       }
    public void setPin(String pin)                   { this.pin          = pin;          }
    public void setProfileImage(String profileImage) { this.profileImage = profileImage; }
    public void setDepartment(String department)     { this.department   = department;   }
    public void setEmployeeId(String employeeId)     { this.employeeId   = employeeId;   }
    public void setCreatedAt(LocalDateTime c)        { this.createdAt    = c;            }
    public void setUpdatedAt(LocalDateTime u)        { this.updatedAt    = u;            }

    // ── Utility ───────────────────────────────────────────────

    @Override
    public String toString() {
        return String.format("User{id=%d, name='%s', role='%s', faceId=%d, dept='%s'}",
                id, name, role, faceId, department);
    }
}