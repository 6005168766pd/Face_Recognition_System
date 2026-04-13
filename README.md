# 🎭 Face Recognition System

### Java Desktop Application — College Attendance & Role-Based Access Control

**Version 8.0** — InsightFace Edition

![Java](https://img.shields.io/badge/Java-17-orange)
![OpenCV](https://img.shields.io/badge/OpenCV-4.9.0-blue)
![MySQL](https://img.shields.io/badge/MySQL-8.0-blue)
![Maven](https://img.shields.io/badge/Build-Maven-red)
![Swing](https://img.shields.io/badge/UI-Swing_+_FlatLaf-green)
![InsightFace](https://img.shields.io/badge/Recognition-InsightFace_buffalo__l-purple)
![FastAPI](https://img.shields.io/badge/Microservice-FastAPI-teal)
![Python](https://img.shields.io/badge/Python-3.9+-yellow)

A fully-featured, production-grade desktop application that automates college attendance through **real-time face recognition**. The app opens directly to a **camera-only login screen** — no one can access any management panel without being authenticated by their face. After recognition, every user is routed to a **role-appropriate dashboard** with exactly the permissions they are allowed.

**v8.0 upgrades the recognition engine from SFace DNN to InsightFace `buffalo_l` via a Python microservice**, delivering ~95%+ accuracy while keeping the entire Java application — camera, PIN dialog, lockout, dashboards, database — completely intact.

Built with **Java 17**, **InsightFace buffalo_l (ArcFace 512-dim)**, **FastAPI**, **MySQL 8**, and **Java Swing + FlatLaf Dark**, following strict **MVC architecture**.

---

## 📋 Table of Contents

- [What's New in v8.0](#-whats-new-in-v80)
- [System Architecture](#-system-architecture)
- [Authentication Flow](#-authentication-flow)
- [Stability & Security System](#-stability--security-system)
- [Confidence Zones](#-confidence-zones)
- [Role Hierarchy & Permissions](#-role-hierarchy--permissions)
- [Dashboard Features](#️-dashboard-features)
- [Technology Stack](#️-technology-stack)
- [Project Structure](#-project-structure)
- [Database Schema](#️-database-schema)
- [Prerequisites](#-prerequisites)
- [Setup Guide](#-setup-guide)
- [Running the Application](#️-running-the-application)
- [First-Time Bootstrap](#-first-time-bootstrap)
- [User Registration Guide](#-user-registration-guide)
- [Recognition Algorithm](#-recognition-algorithm)
- [Configuration Reference](#️-configuration-reference)
- [Full Changelog](#-full-changelog)
- [Troubleshooting](#-troubleshooting)

---

## 🆕 What's New in v8.0

### InsightFace buffalo_l Integration (Python Microservice)

The face recognition engine has been upgraded from OpenCV SFace DNN (128-dim) to **InsightFace buffalo_l** (ArcFace, 512-dim) delivered via a **FastAPI Python microservice**. The Java application communicates with it over a local REST API — no Python code runs inside the JVM.

| Concern | v7.1 (SFace) | v8.0 (InsightFace) |
|---|---|---|
| Model | SFace ONNX (OpenCV DNN) | buffalo_l (ArcFace via InsightFace) |
| Embedding dims | 128 | 512 |
| Accuracy | ~85% | ~95%+ |
| Runtime | Java (in-process) | Python microservice (FastAPI) |
| Communication | Direct Java method call | HTTP REST (`/recognize`) |
| Fallback | None | Auto-falls back to SFace if Python is down |
| Registration | Java captureFaceSamples() | POST `/register` per frame |
| Embedding format | JSON 128-dim arrays | JSON 512-dim arrays (separate store) |
| Threshold type | Cosine similarity (higher = better) | Cosine distance (lower = better) → converted to confidence |

### New Files Added

| File | Location | Purpose |
|---|---|---|
| `main.py` | `insightface_service/` | FastAPI microservice — full recognition engine |
| `requirements.txt` | `insightface_service/` | Python dependencies |
| `InsightFaceClient.java` | `service/` | Java HTTP client for the microservice |

### Modified Files

| File | Change |
|---|---|
| `AppController.java` | Recognition call routed to `InsightFaceClient`; thresholds updated; fallback added |
| `AddEditUserDialog.java` | Capture loop posts frames to `/register` instead of `captureFaceSamples()` |

### Zero-Impact Components (Untouched)

`FaceRecognitionService.java` · `PinDialog.java` · `MainFrame.java` · `LoginPanel.java` · `CameraPanel.java` · All dashboards · `UserService.java` · `AttendanceService.java` · `UserDAO.java` · `AttendanceDAO.java` · `schema.sql` · `pom.xml` · `Main.java`

---

## 🏗 System Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                    Java Application (FRS)                        │
│                                                                  │
│  Main.java → Splash → LoginPanel (camera auto-starts)           │
│                │                                                 │
│    FaceRecognitionService.openCamera()                          │
│    FaceRecognitionService.grabFrame()       ← OpenCV camera     │
│    FaceRecognitionService.detectFaces()     ← Haar Cascade      │
│                │                                                 │
│    AppController.processFrame()                                  │
│                │                                                 │
│    InsightFaceClient.recognize(BufferedImage)                   │
│                │                                                 │
└────────────────┼────────────────────────────────────────────────┘
                 │ HTTP POST /recognize
                 │ multipart/form-data (JPEG)
                 ▼
┌─────────────────────────────────────────────────────────────────┐
│              Python Microservice (FastAPI)                        │
│                    localhost:8000                                 │
│                                                                  │
│  InsightFace FaceAnalysis(buffalo_l, CPU)                       │
│    → Detect face in image                                        │
│    → Extract 512-dim ArcFace embedding                          │
│    → L2-normalise                                                │
│    → TOP-K cosine distance matching                              │
│    → Margin check (ambiguity rejection)                          │
│                                                                  │
│  Returns: { status, user_id, confidence }                        │
└─────────────────────────────────────────────────────────────────┘
                 │
                 ▼
┌─────────────────────────────────────────────────────────────────┐
│           Back in Java — existing logic resumes                  │
│                                                                  │
│  Stability gate (3 consecutive frames)                           │
│  Zone routing → PIN dialog OR direct login                       │
│  Session lockout (3 wrong PINs → 30s)                            │
│  markAttendance() → routeToDashboard()                           │
└─────────────────────────────────────────────────────────────────┘
```

### Graceful Fallback

If the Python service is unavailable (not started, timeout, crash), `AppController.recognizeWithFallback()` transparently falls back to the original SFace pipeline. The system **never hard-crashes** due to the microservice being down.

```
InsightFaceClient.recognize()
  └── HTTP error / timeout?
        └── LOG.warn("Falling back to SFace")
              └── faceService.recognizeAll()   ← original Java path
```

---

## 🔐 Authentication Flow

```
App launches → Splash → LoginPanel (camera auto-starts)
                               │
                   Haar Cascade face detection (Java/OpenCV)
                               │
                   Frame sent to Python microservice
                   InsightFace buffalo_l → 512-dim ArcFace embedding
                               │
                   TOP-K cosine distance matching
                   Margin check (reject ambiguous)
                               │
               confidence < THRESHOLD_UNKNOWN (0.55)?
                   YES → discard frame, stableCount unchanged
                   NO  → stableCount++ if same faceId, else reset
                               │
               stableCount >= 3 AND same faceId?
                   NO  → continue accumulating
                   YES → loginInProgress = true
                               │
               confidence >= THRESHOLD_STRONG (0.65)?
               ┌───────────────────┴───────────────────┐
              YES                                      NO
          Direct login                         PIN dialog (callback)
               │                          PIN correct → proceed
               │                          PIN wrong × 3 → LOCKOUT 30s
               └───────────────────────────────────────┘
                               │
                     doLogin(faceId, confidence)
                  markAttendance() → role check → dashboard

          ┌──────────────┬────────────────┬──────────────┬──────────────┐
          │              │                │              │              │
        Admin           HOD           Faculty        Student
   AdminDashboard  HODDashboard   FacultyDash    DashboardPanel
```

---

## 🛡 Stability & Security System

### Three-Stage Confidence Pipeline

**Stage 1 — InsightFace Embedding Matching (Python)**
- Frame sent as JPEG to `/recognize`
- buffalo_l extracts 512-dim ArcFace embedding
- TOP-K (5) cosine distance per user, per-user average computed
- Margin check: if best − second-best < 0.02 → ambiguous, rejected
- Hard reject if distance > 0.45 (confidence < 0.55)

**Stage 2 — Stability Gate (Java)**
- Same faceId required for ≥ 3 consecutive frames above threshold
- Rolling confidence average: `stableConfidence = (prev + current) / 2`
- Resets if faceId changes or confidence drops below threshold

**Stage 3 — Zone Routing (Java)**
- `stableConfidence >= 0.65` → direct login (no PIN)
- `0.55 <= stableConfidence < 0.65` → PIN dialog
- `< 0.55` → rejected, frame discarded

### Session Lockout

After **3 consecutive wrong PINs**:
- `lockoutUntil = now + 30 seconds`
- Camera loop continues but recognition is suppressed
- Live feed shows `ACCESS LOCKED — Ns` countdown in red
- Counters reset on successful login or expiry

### Why InsightFace buffalo_l

buffalo_l uses ArcFace loss training on MS1MV3 (5M images, 93K identities), producing a 512-dimensional embedding that is far more discriminative than SFace's 128-dim output. The larger embedding space means lookalike rejection is much more reliable, and the TOP-K matching + margin check further prevents false positives near threshold boundaries.

---

## 🎯 Confidence Zones

Confidence in Java = `1 − cosine_distance` returned by Python service.

| Confidence (Java) | Cosine Distance (Python) | Zone | Action |
|---|---|---|---|
| `< 0.55` | `> 0.45` | Unknown | Frame discarded silently |
| `0.55 – 0.64` | `0.36 – 0.45` | Medium | Accepted after 3 stable frames → PIN dialog |
| `>= 0.65` | `<= 0.35` | Strong | Accepted after 3 stable frames → direct login |

**Threshold tuning guide:**

| Environment | `THRESHOLD_UNKNOWN` (Java conf) | `THRESHOLD_STRONG` (Java conf) |
|---|---|---|
| Controlled kiosk (tripod, good lighting) | `0.60` | `0.70` |
| Typical classroom / variable lighting | `0.55` | `0.65` ← default |
| Mixed photo + live registrations | `0.50` | `0.60` |

To adjust, edit `InsightFaceClient.java`:
```java
public static final double THRESHOLD_STRONG  = 0.65;
public static final double THRESHOLD_UNKNOWN = 0.55;
```

---

## 👥 Role Hierarchy & Permissions

| Permission | Admin | HOD | Faculty | Student |
|---|:---:|:---:|:---:|:---:|
| View own profile + attendance | ✅ | ✅ | ✅ | ✅ |
| View all departments' attendance | ✅ | ❌ | ❌ | ❌ |
| View own department's attendance | ✅ | ✅ | ❌ | ❌ |
| View dept student attendance only | ✅ | ✅ | ✅ | ❌ |
| Department summary (present today) | ✅ | ✅ (own) | ❌ | ❌ |
| Add users (any role, any dept) | ✅ | ❌ | ❌ | ❌ |
| Add Faculty / Student in own dept | ✅ | ✅ | ❌ | ❌ |
| Edit / Delete any user | ✅ | ❌ | ❌ | ❌ |
| Edit / Delete own dept users | ✅ | ✅ | ❌ | ❌ |
| Recapture / update face samples | ✅ | ✅ | ❌ | ❌ |
| Export attendance PDF / Excel | ✅ | ✅ (own dept) | ✅ (students only) | ❌ |

---

## 🖥️ Dashboard Features

### 🛡 Admin Dashboard (3 tabs)

**Overview** — Profile card with avatar + role badge; System stat boxes (Total Users, Students, Faculty, HODs, Admins, Present Today); recognition model status; department summary table with attendance % colour coding (green ≥75%, amber ≥50%, red <50%).

**Users** — Full CRUD with live name/email/role search; role dropdown filter; role colour-coded table (violet=Admin, amber=HOD, cyan=Faculty, blue=Student).

**Attendance** — Date range + department filter; status colour renderer; PDF + Excel export.

### 🧑‍💼 HOD Dashboard (3 tabs)

**My Profile** — Profile card with Cabin Number; dept stat boxes (Teachers, Students, Subjects, Present Today); employment 3-column grid.

**Department** — Faculty list table; year-wise student stat boxes (1st–4th Year); full CRUD scoped to own department with role + dept pre-locked.

**Attendance** — Role filter (All / Faculty / Student); date range filter; PDF + Excel export.

### 👨‍🏫 Faculty Dashboard (2 tabs)

**My Profile** — Profile + Academic details card (Qualification, Specialization, Joining Date); live student present-today count; employment 3-column grid.

**Student Attendance** — Student-only records (own row excluded); date range filter; PDF + Excel export.

### 🎓 Student Dashboard (single page, 4 cards)

Profile card (Roll No, Course, Year, Semester) · Attendance card (status badge, check-in, quick stats) · Academic Details (10th/12th marks, CGPA) · Semester Performance JTable · Address card.

---

## 🛠️ Technology Stack

### Java Application

| Component | Technology | Version |
|---|---|---|
| Language | Java | 17 |
| GUI | Java Swing + FlatLaf Dark | 3.2.5 |
| Computer Vision | OpenCV (openpnp build) | 4.9.0-0 |
| Face Detection | Haar Cascade | — |
| Face Recognition | **InsightFaceClient → HTTP** | v1.0 (v8.0 new) |
| Legacy Recognition | OpenCV DNN + SFace ONNX | 2021dec (fallback) |
| HTTP Client | java.net.http.HttpClient | JDK 17 built-in |
| Build | Apache Maven | 3.9+ |
| Database | MySQL | 8.0+ |
| JDBC | mysql-connector-java | 8.0.33 |
| PDF Export | iTextPDF | 5.5.13.3 |
| Excel Export | Apache POI | 5.2.4 |
| Logging | SLF4J + Logback | 2.0.9 |

### Python Microservice (v8.0 new)

| Component | Technology | Version |
|---|---|---|
| Language | Python | 3.9+ |
| Web Framework | FastAPI | 0.111.0 |
| ASGI Server | Uvicorn | 0.29.0 |
| Face Recognition | InsightFace | 0.7.3 |
| Recognition Model | buffalo_l (ArcFace) | MS1MV3 trained |
| Inference Runtime | ONNX Runtime (CPU) | 1.17.3 |
| Image Processing | Pillow | 10.3.0 |
| Numerics | NumPy | 1.26.4 |

> **No new Java Maven dependencies.** `InsightFaceClient` uses only `java.net.http` (JDK 17 built-in) and `javax.imageio.ImageIO`.

> **buffalo_l model** (~400 MB) auto-downloads from InsightFace CDN on first Python startup into `~/.insightface/models/buffalo_l/`.

---

## 📁 Project Structure

```
Face_Recognition_System/
│
├── insightface_service/                       ← ★ NEW in v8.0 (Python microservice)
│   ├── main.py                                ← FastAPI app — full recognition engine
│   ├── requirements.txt                       ← pip dependencies
│   └── embeddings/                            ← Auto-created; one JSON per user
│       └── user_<faceId>.json                 ← 512-dim ArcFace embeddings
│
├── src/main/java/com/college/frs/
│   ├── Main.java                              ← Entry point; bootstrap bypass
│   │
│   ├── controller/
│   │   └── AppController.java                ← ★ MODIFIED in v8.0
│   │         ├── AppController(FaceRecognitionService, MainFrame)
│   │         ├── InsightFaceClient insightFaceClient  ← ★ NEW field
│   │         ├── startCamera() / stopCamera()
│   │         ├── processFrame()
│   │         │     ├── faceService.detectFaces()      ← still Java/OpenCV
│   │         │     ├── insightFaceClient.recognize()  ← ★ NEW — sends to Python
│   │         │     ├── recognizeWithFallback()         ← ★ NEW — SFace fallback
│   │         │     ├── stability gate (unchanged)
│   │         │     └── stableCount >= 3 → doLogin() or showPinDialog()
│   │         ├── doLogin(faceId, confidence)           ← unchanged
│   │         ├── showPinDialog(result)                 ← unchanged (type updated)
│   │         ├── routeToDashboard()                    ← unchanged
│   │         ├── loginAs(User)                         ← unchanged
│   │         ├── logout()                              ← unchanged
│   │         └── isModelTrained()                      ← ★ MODIFIED — checks both
│   │
│   ├── service/
│   │   ├── InsightFaceClient.java             ← ★ NEW in v8.0
│   │   │     ├── recognize(BufferedImage)      ← POST /recognize
│   │   │     ├── registerSample(faceId, img)  ← POST /register
│   │   │     ├── deleteEmbeddings(faceId)     ← DELETE /embeddings/{id}
│   │   │     ├── isServiceAvailable()         ← GET /health
│   │   │     ├── RecognitionResult (inner)
│   │   │     │     ├── isRecognized()
│   │   │     │     ├── isDirectLogin()         ← conf >= THRESHOLD_STRONG
│   │   │     │     ├── requiresPin()           ← conf in medium zone
│   │   │     │     ├── getLabel()              ← faceId (int)
│   │   │     │     ├── getConfidence()         ← 0.0–1.0
│   │   │     │     └── getConfidencePct()      ← (int)(conf × 100)
│   │   │     ├── THRESHOLD_STRONG  = 0.65
│   │   │     └── THRESHOLD_UNKNOWN = 0.55
│   │   │
│   │   ├── FaceRecognitionService.java        ← unchanged (v7.0) — used for
│   │   │                                         camera, detection, SFace fallback
│   │   ├── EmbeddingStore.java                ← unchanged — used by SFace fallback
│   │   ├── UserService.java                   ← unchanged
│   │   └── AttendanceService.java             ← unchanged
│   │
│   ├── dao/
│   │   ├── DatabaseConnection.java            ← unchanged
│   │   ├── UserDAO.java                       ← unchanged
│   │   └── AttendanceDAO.java                 ← unchanged
│   │
│   ├── model/
│   │   ├── User.java                          ← unchanged
│   │   ├── UserDetails.java                   ← unchanged
│   │   ├── UserProfile.java                   ← unchanged
│   │   └── AttendanceRecord.java              ← unchanged
│   │
│   ├── view/
│   │   ├── LoginPanel.java                    ← unchanged
│   │   ├── MainFrame.java                     ← unchanged
│   │   ├── PinDialog.java                     ← unchanged
│   │   ├── AdminDashboard.java                ← unchanged
│   │   ├── HODDashboard.java                  ← unchanged
│   │   ├── FacultyDashboard.java              ← unchanged
│   │   ├── DashboardPanel.java                ← unchanged
│   │   ├── CameraPanel.java                   ← unchanged
│   │   ├── AddEditUserDialog.java             ← ★ MODIFIED in v8.0
│   │   │     └── capture loop now calls
│   │   │           insightFaceClient.registerSample() per frame
│   │   ├── AttendancePanel.java               ← unchanged
│   │   ├── HomePanel.java                     ← unchanged
│   │   └── UserManagementPanel.java           ← unchanged
│   │
│   └── utils/
│       ├── Config.java                        ← unchanged
│       ├── UIUtils.java                       ← unchanged
│       ├── FileUtils.java                     ← unchanged
│       ├── ExportUtils.java                   ← unchanged
│       ├── AppLogger.java                     ← unchanged
│       ├── ImageUtils.java                    ← unchanged
│       └── UIHelper.java                      ← unchanged
│
├── src/main/resources/
│   ├── config.properties                      ← unchanged
│   ├── logback.xml                            ← unchanged
│   └── haarcascades/
│       └── haarcascade_frontalface_default.xml← unchanged
│
├── models/
│   └── face_recognition_sface_2021dec.onnx   ← kept for SFace fallback
│
├── embeddings/                                ← SFace fallback embeddings (128-dim)
│   └── user_<faceId>.json
│
├── faces/                                     ← Sample images (UI display only)
├── profiles/
├── logs/frs.log
├── database/schema.sql                        ← unchanged
├── pom.xml                                    ← unchanged (no new dependencies)
└── README.md
```

---

## 🗄️ Database Schema

```sql
-- face_recognition_v2  (no changes in v8.0)

users (
    id INT PK AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    gender VARCHAR(20),
    email VARCHAR(150),
    phone VARCHAR(20),
    role VARCHAR(30) DEFAULT 'Student',  -- Admin|HOD|Faculty|Student
    face_id INT UNIQUE,
    pin VARCHAR(4) NOT NULL DEFAULT '0000',
    created_at TIMESTAMP
)

-- Role-specific tables (PK = FK → users.id, ON DELETE CASCADE)
student_details ( id, roll_number, department, year, section,
                  address, father_name, date_of_birth, profile_image, notes )
faculty_details ( id, employee_id, department, qualification, specialization,
                  joining_date, date_of_birth, address, profile_image, notes )
hod_details     ( id, employee_id, department, qualification,
                  joining_date, date_of_birth, address, profile_image, notes )
admin_details   ( id, employee_id, address, profile_image, notes )

attendance ( id, user_id FK, check_in TIMESTAMP, check_out TIMESTAMP,
             date DATE, status VARCHAR(20), confidence DOUBLE )

-- Flat view (used by UserDAO for all reads)
v_user_profiles → COALESCE across all four role tables
```

---

## ✅ Prerequisites

### Java Side

| Tool | Version | Download |
|---|---|---|
| JDK | 17 | https://adoptium.net |
| Apache Maven | 3.9+ | https://maven.apache.org/download.cgi |
| MySQL | 8.0+ | https://dev.mysql.com/downloads/installer |
| IntelliJ IDEA | Any | https://www.jetbrains.com/idea/download |

### Python Microservice (v8.0 new)

| Tool | Version | Notes |
|---|---|---|
| Python | 3.9–3.12 | https://python.org/downloads |
| pip | 23+ | Included with Python |
| Disk space | ~500 MB | For buffalo_l model cache |
| RAM | 2 GB+ | Model loads fully into memory |

---

## 🚀 Setup Guide

### Step 1 — Open Java project

IntelliJ IDEA → File → Open → Load Maven Project

### Step 2 — Download SFace model (for fallback)

```
https://github.com/opencv/opencv_zoo/tree/main/models/face_recognition_sfacemodel
```
Save to `Face_Recognition_System/models/face_recognition_sface_2021dec.onnx`

### Step 3 — Create database

```cmd
mysql -u root -p < database/schema.sql
```

### Step 4 — Configure database credentials

Create `src/main/resources/config.properties`:
```properties
db.url=jdbc:mysql://localhost:3306/face_recognition_v2?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
db.user=root
db.password=YOUR_MYSQL_PASSWORD_HERE
```

### Step 5 — Add Haar Cascade

Copy `haarcascade_frontalface_default.xml` to:
`src/main/resources/haarcascades/haarcascade_frontalface_default.xml`

### Step 6 — Build Java application

```cmd
mvn clean package -DskipTests
```

### Step 7 — Set up Python microservice (v8.0 new)

```bash
cd insightface_service

# Create virtual environment
python -m venv venv

# Activate (Windows)
venv\Scripts\activate
# Activate (Linux/macOS)
source venv/bin/activate

# Install dependencies (buffalo_l downloads on first run, ~400 MB)
pip install -r requirements.txt
```

---

## ▶️ Running the Application

### Start order: Python first, then Java

**Terminal 1 — Python microservice**
```bash
cd insightface_service
venv\Scripts\activate        # Windows
source venv/bin/activate     # Linux/macOS
python main.py
# → Uvicorn running on http://0.0.0.0:8000
# → buffalo_l model loaded
```

**Terminal 2 — Java application**
```bash
# From IntelliJ
Right-click Main.java → Run 'Main.main()'

# From JAR
java -jar target/face-recognition-system-1.0.0.jar

# Custom microservice URL (if Python runs on a different machine)
java -Dinsightface.url=http://192.168.1.50:8000 -jar target/face-recognition-system-1.0.0.jar
```

**Verify Python service is running:**
```bash
curl http://localhost:8000/health
# {"status":"ok","model":"buffalo_l","enrolled_users":0,...}
```

**API Explorer:** http://localhost:8000/docs

---

## 🔰 First-Time Bootstrap

```sql
USE face_recognition_v2;
INSERT IGNORE INTO users (name, gender, email, role, face_id, pin)
    VALUES ('Your Name', 'Male', 'admin@college.edu', 'Admin', 1, '1234');
INSERT IGNORE INTO admin_details (id, employee_id)
    VALUES (LAST_INSERT_ID(), 'ADMIN001');
```

Start Python service → Start Java app → bootstrap login fires automatically → Admin Dashboard opens → register users → logout → face recognition active.

---

## 👤 User Registration Guide

### Live Capture (recommended)

1. Start both services
2. Admin/HOD → Add User → fill details → 📷 Live Capture → Start Capture
3. Face 30 frames to camera — each frame is POSTed to Python `/register`
4. buffalo_l extracts 512-dim embedding per frame
5. 30 embeddings saved to `insightface_service/embeddings/user_<faceId>.json`

### Photo Upload

1. Add User → 🖼 Upload Photo → Add Photos (1–5) → Process → Register User
2. Frames are POSTed to `/register/batch` — buffalo_l processes each image

**Best 5-photo set:** College ID · Dept website · Casual (WhatsApp) · Same casual cropped · LinkedIn/Google

**Recapture:** Edit dialog → 📷 Live Capture or 🖼 Upload → Save Changes. faceId preserved, old embeddings overwritten.

> ⚠️ **Important:** Existing SFace embeddings (128-dim, from v7.x) are **not compatible** with InsightFace (512-dim). All users must be re-enrolled after upgrading to v8.0.

---

## 🧠 Recognition Algorithm

### Python Microservice (buffalo_l)

```
POST /recognize  ←  JPEG image from Java

PIL Image → BGR numpy array
  → InsightFace FaceAnalysis.get()
        → RetinaFace detection
        → ArcFace 512-dim embedding extraction
        → L2 normalisation
  → matchEmbedding(query):
        for each user:
          compute cosine_distance(query, sample_i) for all samples
          sort ascending, take TOP-K=5 average
        best  = user with lowest TOP-K avg distance
        check margin: (second_best − best) >= 0.02  else reject (ambiguous)
        distance > 0.45  →  { "status": "unknown",     "confidence": 1−dist }
        distance ≤ 0.45  →  { "status": "recognized",  "user_id": "...",
                               "confidence": 1−dist }
```

### Java AppController (stability gate — unchanged)

```
processFrame():
  confidence < 0.55        →  discard, no state change
  same faceId as before    →  stableCount++; stableConfidence rolling avg
  different faceId          →  stableCount = 1
  stableCount >= 3          →  fire doLogin() or showPinDialog()

  confidence >= 0.65  →  direct login
  0.55–0.64           →  PIN dialog
  < 0.55              →  rejected
```

---

## ⚙️ Configuration Reference

### Java (`AppController.java` / `InsightFaceClient.java`)

| Constant | Location | Default | Effect |
|---|---|---|---|
| `THRESHOLD_STRONG` | `InsightFaceClient` | `0.65` | Above → direct login |
| `THRESHOLD_UNKNOWN` | `InsightFaceClient` | `0.55` | Below → hard reject |
| `insightface.url` | JVM property | `http://localhost:8000` | Python service URL |
| `MAX_PIN_FAILURES` | `AppController` | `3` | Wrong PINs before lockout |
| `LOCKOUT_SECONDS` | `AppController` | `30` | Lockout duration |
| `CAMERA_FPS` | `AppController` | `30` | Camera loop rate |
| `CAMERA_INDEX` | `Config` | `0` | Webcam device index |
| Late cutoff | `AttendanceService` | `09:15 AM` | After → status = "Late" |

### Python (`main.py` / environment variables)

| Variable | Default | Effect |
|---|---|---|
| `INSIGHTFACE_MODEL` | `buffalo_l` | InsightFace model name |
| `EMBEDDINGS_PATH` | `embeddings` | Folder for user JSON files |
| `DET_SIZE` | `320` | Detection resolution (px) |
| `THRESHOLD_STRONG` | `0.35` | Distance ≤ this → strong match |
| `THRESHOLD_UNKNOWN` | `0.45` | Distance > this → unknown |
| `SERVICE_HOST` | `0.0.0.0` | Bind address |
| `SERVICE_PORT` | `8000` | Bind port |

---

## 📜 Full Changelog

### v8.0 — InsightFace Edition
- **ADDED:** `insightface_service/main.py` — FastAPI microservice with buffalo_l
- **ADDED:** `insightface_service/requirements.txt` — Python dependencies
- **ADDED:** `InsightFaceClient.java` — Java HTTP client for the microservice
- **ADDED:** `InsightFaceClient.RecognitionResult` — mirrors `FaceRecognitionService.RecognitionResult`
- **ADDED:** `AppController.recognizeWithFallback()` — SFace fallback when Python is down
- **ADDED:** `AppController.bufferedImageToMat()` — fallback path Mat reconstruction
- **MODIFIED:** `AppController.processFrame()` — recognition routed to `InsightFaceClient`
- **MODIFIED:** `AppController.isModelTrained()` — returns true if either service is ready
- **MODIFIED:** `AddEditUserDialog.startLiveCapture()` — frames posted to `/register`
- **CHANGED:** Thresholds migrated from `FaceRecognitionService` constants to `InsightFaceClient` constants
- **UNCHANGED:** PIN dialog · lockout · camera lifecycle · all dashboards · DB schema · pom.xml

### v7.1 — Compile-Fixed Security Edition
- **FIXED:** Duplicate `routeToRole()` overloads removed
- **FIXED:** `AttendanceService` no-arg constructor
- **FIXED:** `markPresent()` → `markAttendance(userId, confidence)`
- **FIXED:** `getProfileById()` Optional unwrapped
- **FIXED:** `verifyPin()` → inline `user.getPin().equals(pin)`
- **ADDED:** Stability variables (`stableCount`, `lastFaceId`, `stableConfidence`)
- **ADDED:** Confidence pre-filter: frames below `THRESHOLD_UNKNOWN` discarded
- **ADDED:** Rolling confidence average across stable frames
- **ADDED:** Session lockout: 30s lock after 3 wrong PINs; red overlay on live feed
- **ADDED:** Callback-based `PinDialog` API

### v7.0 — Accuracy & Security Edition
- `REQUIRED_CONSECUTIVE_FRAMES = 20` exposed as public constant
- `AppController(FaceRecognitionService, MainFrame)` constructor
- Rich `drawFaceOverlay()` overload
- `matToBufferedImage(Mat)` static method

### v6.1 — Camera Capture + Recognition Fixes
- `captureFaceSamples()` opens its own `VideoCapture`
- 5-frame warmup, largest face selection
- `matchEmbedding()` uses per-user average

### v6.0 — SFace DNN Engine
- `CustomLBPHRecognizer` replaced with SFace ONNX
- `EmbeddingStore` — JSON persistence
- Cosine similarity matching

### v5.2 — Role-Specific Schema
- Four role-specific detail tables + `v_user_profiles` view
- `UserDetails` + `UserProfile` updated

### v5.1 — Enriched Dashboards
- All four dashboards restructured with card-based sections

---

## 🔍 Troubleshooting

### Python Microservice

| Problem | Solution |
|---|---|
| `pip install insightface` fails | Try `pip install insightface --no-deps` then install numpy/onnxruntime separately |
| buffalo_l download fails | Manually download from [InsightFace GitHub](https://github.com/deepinsight/insightface/tree/master/model_zoo) → place in `~/.insightface/models/buffalo_l/` |
| Service starts but no faces detected | Ensure image is at least 320×320 and well-lit |
| Always returns `unknown` | No embeddings registered — add users first |
| Port 8000 already in use | `SERVICE_PORT=9000 python main.py` and update Java `-Dinsightface.url` |

### Java — InsightFace Integration

| Problem | Solution |
|---|---|
| `Connection refused` on startup | Start Python service first; Java will fall back to SFace |
| `ClassNotFoundException: InsightFaceClient` | Check file is in `service/` package; rebuild with `mvn clean package` |
| Recognition always falls back to SFace | Python service not running; check Terminal 1 |
| Confidence always 0 after upgrade | Re-enroll users — SFace embeddings are incompatible with InsightFace |
| `insightface.url` not picked up | Pass as JVM arg: `-Dinsightface.url=http://localhost:8000` |
| Slow first recognition (~2s) | Normal — buffalo_l warms up on first inference; subsequent frames ~200–400ms |

### General

| Problem | Solution |
|---|---|
| Cannot open webcam | Close Teams/Zoom; try `Config.CAMERA_INDEX = 1` |
| Access locked | 3 wrong PINs → 30s lockout; wait for countdown |
| Database connection failed | Check DB name is `face_recognition_v2` |
| App crashes on startup | Check `logs/frs.log` for full stack trace |
| HOD cannot see dept users | `department` must match exactly (case-sensitive) |
| BUILD FAILURE — cannot find symbol | Invalidate Caches → Restart → `mvn clean package -DskipTests` |

---

## 📐 Architecture Notes

### Security Layers (in order)

1. Haar Cascade — face must be detected in Java
2. Frame sent to Python — InsightFace buffalo_l embedding extracted
3. TOP-K cosine distance + margin check — ambiguous matches rejected
4. Hard distance gate — distance > 0.45 always rejected
5. Stability gate — 3 frames same faceId above confidence threshold
6. Session lockout check
7. PIN verification (callback-based) for medium confidence zone
8. Session lockout after 3 PIN failures
9. Role routing → correct dashboard
10. Faculty attendance filter → student-only records

### Threadinguvi

```
camera-loop (30fps ScheduledExecutorService)
  └── processFrame()
        ├── faceService.detectFaces()                  (OpenCV, camera thread)
        ├── insightFaceClient.recognize()              (HTTP, camera thread — blocking)
        │     └── POST http://localhost:8000/recognize
        └── SwingUtilities.invokeLater → PIN / login

capture-preview (30fps ScheduledExecutorService, AddEditUserDialog)
  └── live preview + insightFaceClient.registerSample() per accepted frame

EDT — all Swing component updates via SwingUtilities.invokeLater

SwingWorker (attendance queries)
  └── background DB query → EDT table update
```

### Microservice API Reference

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/health` | Liveness check |
| `POST` | `/recognize` | Recognize face in image |
| `POST` | `/register` | Add one embedding sample |
| `POST` | `/register/batch` | Add multiple samples (photo upload) |
| `DELETE` | `/embeddings/{face_id}` | Remove user embeddings |
| `POST` | `/reload` | Hot-reload embeddings from disk |

Interactive docs: **http://localhost:8000/docs**

---

**Version:** 8.0 — InsightFace buffalo_l + FastAPI Microservice + SFace Fallback + Full v7.1 Feature Set