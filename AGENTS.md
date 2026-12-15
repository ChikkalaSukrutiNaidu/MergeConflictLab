# AGENTS.md — MergeConflict Lab Engineering Guidelines

These instructions apply to all AI coding agents and contributors working on **MergeConflict Lab** across all development phases.

---

## 1. Project Stack

- **Backend:** Java 25, Spring Boot 4.0.10 (respect the existing `backend/pom.xml`), Maven Wrapper (`mvnw` / `mvnw.cmd`)
- **Frontend:** React + JavaScript + Vite + Axios (no TypeScript)
- **Database:** MySQL + Spring Data JPA
- **Git Integration:** Git CLI executed safely via Java `ProcessBuilder` (no JGit)
- **API Style:** REST APIs under `/api`

Do **not** introduce Python/FastAPI, TypeScript, LangGraph, Kafka, Redis, MongoDB, microservices, Docker as a mandatory dependency, or unnecessary frameworks without explicit user approval.

---

## 2. Existing Configuration

- **Backend Port:** `8081` (`server.port=${SERVER_PORT:8081}`)
- **Frontend Port:** `5173` (Vite dev server proxying `/api` to `http://localhost:8081`)
- **Database:** MySQL schema `mergeconflict_lab`
- **API Prefix:** `/api`
- **Credentials & Secrets:** Configured strictly via environment variables (`DB_USERNAME`, `DB_PASSWORD`, optional `DB_URL`, and future AI API keys). Never hardcode passwords, tokens, or API keys anywhere in source files or frontend code.

---

## 3. Mandatory Rules

### Codebase & Architecture Integrity
1. **Inspect before editing:** Read relevant existing files (`pom.xml`, `application.properties`, Java classes, React components, API service, and CSS) before modifying anything.
2. **Preserve completed functionality:** Keep all previously completed phases working cleanly.
3. **Never recreate from scratch:** Extend the existing project structure rather than regenerating or replacing working modules unnecessarily.
4. **Keep the stack consistent:** Never change the technology stack, backend port (`8081`), frontend port (`5173`), database (`mergeconflict_lab`), or `/api` proxy configuration without explicit approval.
5. **Ask before major architectural changes:** Propose and get approval before altering core architecture, database strategy, or package boundaries.

### Security & Secret Handling
6. **Never hardcode credentials or API keys:** Always read database passwords and external AI API keys from environment variables, and ensure `.env` remains excluded in `.gitignore`.
7. **Never expose sensitive internals:** Do not return environment variables, stack traces, or embedded Git remote credentials in API responses or UI output.

### Git Safety & Process Execution
8. **Never modify the user's original Git repository:** Original repositories must remain strictly untouched during conflict detection, resolution, and validation.
9. **Isolate merge experiments:** Perform experimental merges, conflict resolutions, and validations only inside isolated temporary repository copies (and clean up temporary directories safely).
10. **Never automatically commit or push:** Never run `git commit` or `git push` automatically on user repositories.
11. **Never execute destructive Git commands against the original repository:** Never run `git reset --hard`, `git clean`, `git checkout`, `git merge`, or branch deletion on the user's original repository.
12. **Use `ProcessBuilder` with argument lists:** Never concatenate user input into shell command strings (`cmd /c`, `sh -c`). Always pass explicit argument lists, disable interactive prompts (`GIT_TERMINAL_PROMPT=0`), and enforce process timeouts.
13. **Validate all inputs and paths:** Normalize and validate every user input and repository path before passing it to Git or persistence layers.

### Quality, Testing & Scope Control
14. **Add meaningful tests and error handling:** Write JUnit / Spring Boot tests (using `@TempDir` test repositories and mocks where appropriate) and proper loading/empty/error states in React.
15. **Run verification after every phase:** Always run `.\mvnw.cmd test` in `backend/` and `npm run build` in `frontend/` after each phase, and fix all errors before declaring the phase complete.
16. **Strict phase scope:** Implement only the requested phase. Do not implement future phases prematurely, delete working features, or modify unrelated files.
17. **Document every change:** Clearly explain all created and modified files in beginner-friendly language.

---

## 4. Standard Development Workflow (Every Phase)

1. **Inspect** the existing implementation and structure.
2. **Plan** briefly and present the plan before large or structural changes.
3. **Implement** only the requested phase while keeping code clean, modular, and beginner-friendly.
4. **Run Backend Tests:**
   ```powershell
   cd backend
   .\mvnw.cmd test
   ```
5. **Run Frontend Production Build:**
   ```powershell
   cd frontend
   npm run build
   ```
6. **Verify** that previous phases' endpoints and UI features still work.
7. **Fix** any compilation, test, or runtime failures honestly (never fake results or skip failing assertions).
8. **Report** files created/modified, database/API/Git changes, exact test/build outputs, and exact run commands.
9. **Wait for user approval** before moving to the next phase.

---

## 5. Code Quality Goals

Keep all code:
- **Beginner-friendly & explainable:** Clear naming, small single-purpose methods, concise docstrings, and comments explaining *why* (especially around Git safety).
- **Maintainable:** Clean separation across `controller`, `service`, `repository`, `entity`, `dto`, `config`, and `exception` on the backend, and `pages`, `components`, `services`, and `styles` on the frontend.
- **Portfolio-ready:** Demonstrates solid Software Engineering and AI Engineering discipline with real Git behavior, strict safety guarantees, and reliable automated testing.
