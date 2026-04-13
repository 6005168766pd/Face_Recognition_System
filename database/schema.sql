-- ============================================================
--  Face Recognition System v2  —  Database Schema
--  Database : face_recognition_v2
--  Run      : mysql -u root -p < schema.sql
-- ============================================================

DROP DATABASE IF EXISTS face_recognition_v2;
CREATE DATABASE face_recognition_v2
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE face_recognition_v2;

-- ── Core users table (shared by all roles) ────────────────────────────────
CREATE TABLE users (
                       id          INT          PRIMARY KEY AUTO_INCREMENT,
                       name        VARCHAR(100) NOT NULL,
                       gender      VARCHAR(20),
                       email       VARCHAR(150),
                       phone       VARCHAR(20),
                       role        VARCHAR(30)  NOT NULL DEFAULT 'Student',   -- Admin|HOD|Faculty|Student
                       face_id     INT          UNIQUE,                        -- LBPH label
                       pin         VARCHAR(4)   NOT NULL DEFAULT '0000',       -- 4-digit PIN
                       created_at  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
);

-- ── Student-specific details ──────────────────────────────────────────────
CREATE TABLE student_details (
                                 id            INT          PRIMARY KEY,                  -- FK → users.id
                                 roll_number   VARCHAR(30),
                                 department    VARCHAR(100),
                                 year          VARCHAR(20),                               -- 1st / 2nd / 3rd / 4th
                                 section       VARCHAR(10),
                                 address       VARCHAR(300),
                                 father_name   VARCHAR(100),
                                 date_of_birth VARCHAR(20),
                                 profile_image VARCHAR(300),
                                 notes         TEXT,
                                 CONSTRAINT fk_student_user FOREIGN KEY (id) REFERENCES users(id) ON DELETE CASCADE
);

-- ── Faculty-specific details ──────────────────────────────────────────────
CREATE TABLE faculty_details (
                                 id              INT          PRIMARY KEY,                -- FK → users.id
                                 employee_id     VARCHAR(50),
                                 department      VARCHAR(100),
                                 qualification   VARCHAR(100),
                                 specialization  VARCHAR(150),
                                 joining_date    VARCHAR(20),
                                 date_of_birth   VARCHAR(20),
                                 address         VARCHAR(300),
                                 profile_image   VARCHAR(300),
                                 notes           TEXT,
                                 CONSTRAINT fk_faculty_user FOREIGN KEY (id) REFERENCES users(id) ON DELETE CASCADE
);

-- ── HOD-specific details ──────────────────────────────────────────────────
CREATE TABLE hod_details (
                             id              INT          PRIMARY KEY,                -- FK → users.id
                             employee_id     VARCHAR(50),
                             department      VARCHAR(100),
                             qualification   VARCHAR(100),
                             joining_date    VARCHAR(20),
                             date_of_birth   VARCHAR(20),
                             address         VARCHAR(300),
                             profile_image   VARCHAR(300),
                             notes           TEXT,
                             CONSTRAINT fk_hod_user FOREIGN KEY (id) REFERENCES users(id) ON DELETE CASCADE
);

-- ── Admin-specific details ────────────────────────────────────────────────
CREATE TABLE admin_details (
                               id              INT          PRIMARY KEY,                -- FK → users.id
                               employee_id     VARCHAR(50),
                               address         VARCHAR(300),
                               profile_image   VARCHAR(300),
                               notes           TEXT,
                               CONSTRAINT fk_admin_user FOREIGN KEY (id) REFERENCES users(id) ON DELETE CASCADE
);

-- ── Attendance (shared — works for all roles) ─────────────────────────────
CREATE TABLE attendance (
                            id          INT       PRIMARY KEY AUTO_INCREMENT,
                            user_id     INT       NOT NULL,
                            check_in    TIMESTAMP,
                            check_out   TIMESTAMP,
                            date        DATE      NOT NULL,
                            status      VARCHAR(20),          -- Present / Late / Absent
                            confidence  DOUBLE    DEFAULT 0,
                            CONSTRAINT fk_att_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- ── Useful indexes ────────────────────────────────────────────────────────
CREATE INDEX idx_att_date      ON attendance(date);
CREATE INDEX idx_att_user_date ON attendance(user_id, date);
CREATE INDEX idx_users_role    ON users(role);
CREATE INDEX idx_users_face    ON users(face_id);

-- ── Convenience view — flat profile for any role ──────────────────────────
-- Returns department + employee_id regardless of which detail table the
-- user's record is in.  Used by UserDAO.findAllUsers() JOIN.
CREATE VIEW v_user_profiles AS
SELECT
    u.id, u.name, u.gender, u.email, u.phone, u.role, u.face_id, u.pin, u.created_at,
    COALESCE(s.department,  f.department,  h.department,  NULL)        AS department,
    COALESCE(f.employee_id, h.employee_id, a.employee_id, NULL)        AS employee_id,
    COALESCE(f.qualification, h.qualification, NULL)                   AS qualification,
    COALESCE(s.roll_number, NULL)                                      AS roll_number,
    COALESCE(s.year,        NULL)                                      AS year,
        COALESCE(s.section,     NULL)                                      AS section,
        COALESCE(f.specialization, NULL)                                   AS specialization,
        COALESCE(f.joining_date, h.joining_date, NULL)                     AS joining_date,
        COALESCE(s.date_of_birth, f.date_of_birth, h.date_of_birth, NULL)  AS date_of_birth,
        COALESCE(s.address, f.address, h.address, a.address, NULL)        AS address,
        COALESCE(s.father_name, NULL)                                      AS father_name,
        COALESCE(s.notes, f.notes, h.notes, a.notes, NULL)                AS notes,
        COALESCE(s.profile_image, f.profile_image, h.profile_image,
                 a.profile_image, NULL)                                    AS profile_image
    FROM users u
    LEFT JOIN student_details s ON s.id = u.id AND u.role = 'Student'
    LEFT JOIN faculty_details f ON f.id = u.id AND u.role = 'Faculty'
    LEFT JOIN hod_details     h ON h.id = u.id AND u.role = 'HOD'
    LEFT JOIN admin_details   a ON a.id = u.id AND u.role = 'Admin';

-- ── Bootstrap Admin (update password in config.properties) ───────────────
INSERT INTO users (name, gender, email, phone, role, face_id, pin)
VALUES ('Admin', 'Male', 'admin@college.edu', '0000000000', 'Admin', 1, '1234');
INSERT INTO admin_details (id, employee_id)
VALUES (LAST_INSERT_ID(), 'ADMIN001');

SELECT 'face_recognition_v2 schema ready.' AS status;
