# MergeConflict Lab

AI-Powered Interactive Git Merge Conflict Resolution Platform.

## Phase 1 Scope

- **Backend:** Spring Boot 4.0.10 (Java 25, Maven Wrapper, Spring WebMVC, Spring Data JPA, MySQL Connector/J)
- **Frontend:** React + Vite + Axios (dark developer UI)
- **Database:** MySQL (`mergeconflict_lab`), configured via environment variables
- **Health Endpoint:** `GET /api/health`

## Environment Variables

Copy `.env.example` to `.env` (never commit `.env`) or export these variables in PowerShell before running the backend:

- `DB_URL` (optional, defaults to `jdbc:mysql://localhost:3306/mergeconflict_lab?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`)
- `DB_USERNAME` (required)
- `DB_PASSWORD` (required)
- `SERVER_PORT` (optional, defaults to `8080`)

## Running on Windows (PowerShell)

### 1. Backend
```powershell
cd C:\Users\sama\OneDrive\Desktop\MergeConflictLab\backend
$env:JAVA_HOME = "C:\Program Files\Java\jdk-25.0.2"
$env:DB_USERNAME = "your_mysql_username"
$env:DB_PASSWORD = "your_mysql_password"
.\mvnw.cmd spring-boot:run
```

### 2. Frontend
```powershell
cd C:\Users\sama\OneDrive\Desktop\MergeConflictLab\frontend
npm install
npm run dev
```
