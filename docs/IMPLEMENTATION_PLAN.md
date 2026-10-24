# CampusFind — Implementation Plan & DevOps Roadmap
**System Title:** Campus Lost & Found Management System  
**Academic Target:** III B.Tech Computer Science & Engineering (CSE) — DevOps Case Study  
**Document Version:** 1.0.0 (Phase 0 Planning)  
**Date:** October 2026  

---

## 1. Environment Inspection & Tooling Baseline

An automated diagnostic scan of the host environment was performed on October 24, 2026. The findings are summarized below:

| Tool | Status | Version Detected | Installed Path | Operational Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Java (JDK)** | **Detected** | **21.0.11 LTS** | `C:\Program Files\Java\jdk-21.0.11\bin\java.exe` | Oracle JDK 21 LTS installed and operational on system PATH. |
| **Java Compiler (javac)** | **Detected** | **21.0.11** | `C:\Program Files\Java\jdk-21.0.11\bin\javac.exe` | Fully functional compiler. |
| **Apache Maven** | **Detected** | **3.9.16** | `C:\Users\Jnapikachowdary\Downloads\apache-maven-3.9.16\bin\mvn.cmd` | Operational on PATH, correctly linked to JDK 21. |
| **Git** | **Detected** | **2.52.0.windows.1** | `C:\Program Files\Git\cmd\git.exe` | Git for Windows installed and operational on PATH. |
| **Jenkins** | **Detected (Active)**| **2.568.2** | `C:\Program Files\Jenkins\jenkins.exe` | Running as an active Windows Service on **port 8081**. |
| **Oracle Database 10g XE** | **Detected (Active)**| **10.2.1015** | Host Service | Occupying port **8080** and **1521**. Port 8080 must not be used for CampusFind. |
| **WSL 2** | **Detected** | **Ubuntu 2.0+** | `wsl.exe` | Installed, currently stopped. Available as backend for containers. |
| **Docker Engine / CLI** | **Not Found** | — | — | Missing from Windows PATH. |
| **Kubectl** | **Not Found** | — | — | Missing from Windows PATH. |
| **Minikube / Kind** | **Not Found** | — | — | Missing from Windows PATH. |
| **PostgreSQL CLI (psql)**| **Not Found** | — | — | Missing from Windows PATH (can run inside Docker or via Spring Data). |

### Non-Disruptive Remediation Strategy for Missing DevOps Tools:
1. **Docker & Kubernetes Solution:**  
   The recommended and cleanest path for Windows 11 with WSL 2 is installing **Docker Desktop for Windows** (with the WSL 2 backend). Enabling the "Kubernetes" toggle in Docker Desktop Settings automatically installs and configures both the **Docker Engine**, **Docker Compose**, and a single-node **Kubernetes cluster with `kubectl`** in one single setup without conflicting with existing software.
2. **PostgreSQL Solution:**  
   PostgreSQL does not need to be installed directly on the Windows host. It will be run as an isolated container via Docker Compose on port `5433:5432` with persistent volume storage, keeping the host clean.

---

## 2. Target Project Directory Structure

All files will reside strictly within `D:\CampusFind`:

```
D:\CampusFind\
├── .git/                                 # Local Git Version Control Repository
├── .gitignore                            # Standard Java, Maven, IDE, and OS ignore rules
├── .gitattributes                       # Enforces LF line-endings for Docker/shell scripts
├── pom.xml                               # Root Maven Project Object Model
├── Jenkinsfile                           # Declarative Jenkins CI/CD Pipeline specification
├── Dockerfile                            # Multi-stage optimized application container definition
├── docker-compose.yml                    # Local multi-container orchestration (App + PostgreSQL)
├── README.md                             # Comprehensive project manual, setup guide & troubleshooting
├── docs/                                 # Engineering, Architecture & Case Study Documentation
│   ├── PROJECT_SPECIFICATION.md          # Functional & non-functional requirements, syllabus mapping
│   ├── ARCHITECTURE.md                   # System architecture, domain model, database DDL & ports
│   ├── IMPLEMENTATION_PLAN.md            # Phased execution roadmap, tests & risk assessment
│   └── CASE_STUDY_REPORT.md              # Academic case study report for III B.Tech submission
├── k8s/                                  # Declarative Kubernetes Manifests
│   ├── secret.yaml                       # Base64 encoded database credentials
│   ├── configmap.yaml                    # Application environment configuration
│   ├── postgres-pvc.yaml                 # Persistent storage claim for database
│   ├── postgres-deployment.yaml          # PostgreSQL database pod deployment
│   ├── postgres-service.yaml             # PostgreSQL internal ClusterIP service
│   ├── campusfind-deployment.yaml        # CampusFind application deployment (2 replicas, health probes)
│   └── campusfind-service.yaml           # CampusFind external NodePort service (port 30085)
├── src/
│   ├── main/
│   │   ├── java/com/campusfind/
│   │   │   ├── CampusFindApplication.java # Spring Boot main entrypoint
│   │   │   ├── config/                   # Custom configuration (WebMvc, Security, DataSeeder)
│   │   │   ├── controller/               # Spring MVC Controllers (Dashboard, Items, Error)
│   │   │   ├── dto/                      # Data Transfer Objects & Form ViewModels with validation
│   │   │   ├── entity/                   # JPA Entities (Item, ItemHistory)
│   │   │   ├── enums/                    # Enums (ItemCategory, ReportType, ItemStatus)
│   │   │   ├── exception/                # Custom business exceptions & @ControllerAdvice handler
│   │   │   ├── repository/               # Spring Data JPA Repositories & Specifications
│   │   │   └── service/                  # Business logic interfaces and implementations
│   │   └── resources/
│   │       ├── application.properties    # Base configuration (port 8085, JPA settings)
│   │       ├── application-test.properties# H2 in-memory test configuration
│   │       ├── application-prod.properties# PostgreSQL production configuration
│   │       ├── schema.sql                # Relational DDL script for reference
│   │       ├── data.sql                  # Initial seed dataset for demo/viva evaluation
│   │       ├── static/                   # Static assets (custom CSS, JS, favicon)
│   │       └── templates/                # Thymeleaf HTML5 views
│   │           ├── index.html            # Dashboard view with statistics & metrics
│   │           ├── layout/main.html      # Reusable master layout with navbar & footer
│   │           ├── items/
│   │           │   ├── list.html         # Browse & filter item catalog
│   │           │   ├── detail.html       # Item details, audit history & status update
│   │           │   ├── report-lost.html  # Report lost item form
│   │           │   └── report-found.html # Report found item form
│   │           └── error/
│   │               ├── 404.html          # Resource not found error page
│   │               └── 500.html          # Internal server error page
│   └── test/
│       ├── java/com/campusfind/
│       │   ├── CampusFindApplicationTests.java # Context load test
│       │   ├── controller/               # MockMvc Web layer integration tests
│       │   ├── repository/               # DataJpaTest persistence slice tests
│       │   └── service/                  # Mockito service layer unit tests
│       └── resources/
│           └── application-test.properties# Isolated H2 test properties
```

---

## 3. Phased Implementation Roadmap

```
+---------------------------------------------------------------------------------------+
| PHASE 0: Project Planning, Architecture & Requirements (COMPLETED)                    |
| - Verify host environment, inspect tools, author planning docs in docs/               |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 1: Project Initialization, Repository & Maven Skeleton (COMPLETED)              |
| - Initialize Git repo, .gitignore, pom.xml with Spring Boot 3.4.2 & Java 21           |
| - Configure application.properties (Port 8085), Actuator health endpoint               |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 2: Domain Modeling, Database Persistence & Business Logic (COMPLETED)           |
| - Implement Enums, Item, ItemHistory entities with JPA annotations                    |
| - Implement Repositories, JPA Specifications, and Services                            |
| - Implement StatusTransitionService with strict state machine validation              |
| - 48 automated tests passed across entity, repository, service, and actuator slices   |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 3: Web MVC Controllers, Form Validation & Responsive UI (COMPLETED)             |
| - Implement DashboardController & ItemWebController with Jakarta Validation           |
| - Build Thymeleaf templates using Bootstrap 5.3 (Dashboard, List, Report, Detail)     |
| - Add flash messages, friendly error views (404/500), and DataSeeder                  |
| - 61 automated tests passed across controller, service, repository, and entity slices |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 4: Automated Testing Suite & Test Verification (COMPLETED)                      |
| - MockMvc Controller tests, JPA repository tests, State machine boundary tests        |
| - 61 automated tests passed with 100% success rate with 'mvn test'                    |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 5: Containerization (Dockerfile & Docker Compose) (COMPLETED & VERIFIED)        |
| - Multi-stage Dockerfile (Eclipse Temurin 21 JRE, unprivileged non-root user)         |
| - docker-compose.yml with PostgreSQL 16 on port 5433 & CampusFind on 8085             |
| - Persistent volume storage and health checks verified UP (/actuator/health)           |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 6: Continuous Integration with Jenkins (ARTIFACTS & CONFIGURATION READY)        |
| - Declarative Jenkinsfile (Checkout, Verify, Compile, 61 Tests, Package, Docker)      |
| - Environment mapping for Windows Jenkins (JAVA_HOME, M2_HOME, DOCKER_BIN)             |
| - Automated Quality Gate: Pipeline aborts on test failure, JUnit report publishing     |
| - Service Logon / Docker daemon cross-session resolution documented                   |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 7: Kubernetes Manifests & Orchestration                                         |
| - Author Secret, ConfigMap, PVC, Deployment & Service manifests                       |
| - Configure Liveness & Readiness health probes targeting /actuator/health             |
| - Validate manifests with 'kubectl apply --dry-run=client'                            |
+---------------------------------------------------------------------------------------+
                                           |
                                           v
+---------------------------------------------------------------------------------------+
| PHASE 8: Documentation, Verification & Case Study Report                              |
| - Comprehensive README.md with setup, execution, testing & troubleshooting guides     |
| - Author CASE_STUDY_REPORT.md for academic viva and project submission               |
| - Prepare Viva demonstration script and technical Q&A checklist                      |
+---------------------------------------------------------------------------------------+
```

---

## 4. Phase Details, Deliverables & Acceptance Criteria

### Phase 1: Project Initialization & Maven Skeleton
- **Scope:** Initialize local Git repository, set up `.gitignore` and `.gitattributes`, configure Maven `pom.xml` with dependencies (Spring Web, Thymeleaf, Spring Data JPA, Validation, Actuator, PostgreSQL, H2, Lombok/Pojos, Test Starter), create main class `CampusFindApplication.java` and `application.properties` set to port `8085`.
- **Deliverables:** `pom.xml`, `.gitignore`, `.gitattributes`, `CampusFindApplication.java`, `application.properties`.
- **Verification:** `mvn clean compile` succeeds; `mvn spring-boot:run` boots application on `http://localhost:8085/actuator/health` responding `{"status":"UP"}`.

### Phase 2: Domain Entities & Business Service Logic
- **Scope:** Define enumerations (`ItemCategory`, `ReportType`, `ItemStatus`), entities (`Item`, `ItemHistory`), repositories (`ItemRepository`, `ItemHistoryRepository`), DTOs (`ItemReportForm`, `ItemStatusUpdateForm`), service interfaces (`ItemService`, `DashboardService`, `StatusTransitionService`) and their implementations.
- **Deliverables:** Entity classes, Enums, Repositories, Services, Custom Exceptions (`ResourceNotFoundException`, `InvalidStatusTransitionException`).
- **Verification:** Unit tests verifying valid and invalid status transitions execute successfully with `mvn test`.

### Phase 3: Web MVC Controllers, Forms & Thymeleaf UI
- **Scope:** Implement `DashboardController`, `ItemWebController`, and `GlobalExceptionHandler`. Develop Thymeleaf views using Bootstrap 5.3:
  - `index.html`: Dashboard with metric cards, category breakdown, recent items.
  - `items/list.html`: Paginated table/cards with multi-criteria search and filter.
  - `items/report-lost.html`: Validated lost item form.
  - `items/report-found.html`: Validated found item form.
  - `items/detail.html`: Item details, audit timeline, status transition action form.
  - `data.sql`: Seed dataset with realistic college campus items (calculators, ID cards, books).
- **Deliverables:** Controllers, DTOs, HTML templates, CSS assets, sample data.
- **Verification:** End-to-end browser walkthrough: navigate dashboard, create lost report, browse items, update status to `RETURNED`.

### Phase 4: Automated Testing & Verification
- **Scope:** Comprehensive test suite:
  - Unit tests for `StatusTransitionService` testing all allowed transitions and rejecting illegal transitions.
  - Repository slice tests (`@DataJpaTest`) testing filtering and aggregate counts.
  - Web MVC tests (`@WebMvcTest` / `@SpringBootTest` with `MockMvc`) testing form submission validation and flash messages.
- **Deliverables:** Minimum 15-20 automated test cases across unit, slice, and integration layers.
- **Verification:** `mvn test` completes with zero failures; surefire reports generated in `target/surefire-reports/`.

### Phase 5: Containerization (Docker & Docker Compose)
- **Scope:** Author multi-stage `Dockerfile` with non-root security. Author `docker-compose.yml` linking `campusfind-app` (port 8085) with `postgres-db` (port 5433).
- **Deliverables:** `Dockerfile`, `docker-compose.yml`, `.dockerignore`.
- **Verification:** Container build succeeds; `docker compose up -d` boots both containers cleanly; web app accessible on `http://localhost:8085`; database records persist across restarts.

### Phase 6: Continuous Integration with Jenkins
- **Scope:** Author declarative `Jenkinsfile` featuring stages:
  1. Checkout SCM
  2. Environment Inspection
  3. Maven Compile
  4. Automated Test Execution
  5. Package Application JAR
  6. Docker Build
  7. Manifest Validation
  8. Post Actions (Always archive test results, Success notification, Failure alert).
- **Deliverables:** `Jenkinsfile`.
- **Verification:** Trigger job inside Jenkins (port 8081). All stages execute green; test result trend graph rendered in Jenkins dashboard.

### Phase 7: Kubernetes Orchestration
- **Scope:** Create declarative Kubernetes YAML manifests for production-style deployment:
  - `secret.yaml` (encoded credentials)
  - `configmap.yaml` (app configuration)
  - `postgres-pvc.yaml` (persistent volume claim)
  - `postgres-deployment.yaml` & `postgres-service.yaml` (database deployment)
  - `campusfind-deployment.yaml` (2 replicas, liveness/readiness probes, resource limits)
  - `campusfind-service.yaml` (NodePort 30085)
- **Deliverables:** `k8s/` directory with 6 verified YAML manifests.
- **Verification:** Manifest validation via `kubectl apply --dry-run=client -f k8s/`.

### Phase 8: Final Documentation & Academic Case Study Report
- **Scope:** Complete project documentation:
  - Comprehensive `README.md` with prerequisites, architecture, build commands, Docker instructions, Jenkins setup, and troubleshooting.
  - Formal academic `docs/CASE_STUDY_REPORT.md` formatted for III B.Tech submission (Problem statement, tools used, CI/CD pipeline architecture, test results, viva questions and model answers).
- **Deliverables:** `README.md`, `docs/CASE_STUDY_REPORT.md`.
- **Verification:** Peer-review checklist verified; all links and instructions validated.

---

## 5. Risk Assessment & Windows-Specific Mitigations

| Risk / Challenge | Severity | Technical Impact | Engineering Mitigation |
| :--- | :--- | :--- | :--- |
| **Port Conflict with Oracle 10g XE** | **High** | Oracle XE occupies port `8080` and `1521`. Default Spring Boot launch will crash with `BindException: Address already in use`. | Set `server.port=8085` in `application.properties`. Docker maps internal `8080` to host `8085`. |
| **Port Conflict with Jenkins** | **Medium** | Jenkins service is active on port `8081`. Any secondary service on 8081 would fail. | Keep CampusFind strictly on `8085`, ensuring clear separation between Jenkins (8081) and the application (8085). |
| **Missing Docker / Kubectl in Host PATH** | **High** | Direct invocation of `docker` or `kubectl` from Windows PowerShell currently returns command not found. | 1. Implement and verify all application code and Maven tests directly via host JDK 21 & Maven 3.9 first.<br>2. Provide clear, non-disruptive guidance to enable Docker Desktop with WSL2 backend.<br>3. Ensure `Jenkinsfile` and Kubernetes manifests are fully structured and syntax-validated. |
| **CRLF vs LF Line Endings in Windows** | **Medium** | Windows Git checks out files with CRLF (`\r\n`), which causes Linux-based Docker containers to fail when executing shell scripts or entrypoints. | Provide a strict `.gitattributes` file enforcing `* text=auto eol=lf` for all scripts, manifests, and Dockerfiles. |
| **Jenkins Workspace Windows Permissions** | **Low** | Jenkins running as a Windows Service under `Local System` or specific service account may encounter access limits on foreign drives. | In the Jenkins job configuration, point directly to `D:\CampusFind` or clone from the local Git repository using a standard relative workspace path. |
| **Database Credential Leakage** | **High** | Hardcoding database passwords in Git repositories violates security best practices and fails academic evaluation. | Externalize all database credentials using Spring Boot environment variable overrides (`SPRING_DATASOURCE_PASSWORD`), Docker Compose `.env` files, and Kubernetes `Secret` objects. |

---

## 6. Definition of Done (DoD) for Full Project

A phase or feature is considered **Done** only when:
1. Source code compiles cleanly without compiler warnings or deprecation notices.
2. All unit and integration tests execute and pass (`BUILD SUCCESS`).
3. State transitions strictly enforce business rules; illegal transitions produce descriptive errors.
4. Input validation is enforced on both client and server sides.
5. No hardcoded secrets, database passwords, or personal credentials exist in source code.
6. The application boots and performs health checks cleanly via Spring Boot Actuator.
7. Documentation clearly explains setup, execution, testing, and viva defense topics.
