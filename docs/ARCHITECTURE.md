# CampusFind — Technical Architecture & System Design
**System Title:** Campus Lost & Found Management System  
**Academic Target:** III B.Tech Computer Science & Engineering (CSE) — DevOps Case Study  
**Document Version:** 1.0.0 (Phase 0 Planning)  
**Date:** October 2026  

---

## 1. Architectural Philosophy & Strategy

The architectural design of **CampusFind** prioritizes **clarity, testability, deployability, and operational simplicity**, strictly catering to the goals of a III B.Tech CSE DevOps demonstration and viva examination:

1. **Monolithic Spring Boot MVC over Distributed Microservices:**  
   A modular monolith in Spring Boot provides a single deployment unit (`.jar`), eliminating unnecessary network hops, inter-service authentication, distributed transaction complexity, and fragile multi-repository synchronization. During a live college viva, a monolithic service can be built, tested, packaged, and containerized in seconds without cluster dependency hazards.

2. **Server-Rendered Thymeleaf over Single Page Applications (SPA):**  
   Coupling Spring Boot with Thymeleaf and Bootstrap 5 avoids Node.js/npm tooling overhead, duplicate build chains, CORS issues, and dual-server orchestration during local evaluations. The entire application compiles through a single Maven command (`mvn clean package`).

3. **Dual-Database Profile Strategy:**  
   - **`dev` / `test` Profile:** Utilizes an embedded **H2 in-memory database** for ultra-fast unit/integration testing in Jenkins without external service dependencies.
   - **`prod` / `docker` / `k8s` Profile:** Utilizes **PostgreSQL 16** with persistent volume mounts, managed connections via HikariCP, and relational database constraints.

4. **Environment Isolation & Conflict Prevention:**  
   During local inspection of the host machine, existing software installations were identified:
   - **Oracle Database 10g Express Edition** is actively running on ports `8080` (HTTP listener) and `1521` (TNS listener).
   - **Jenkins** is actively running as a Windows service on port `8081`.
   
   To guarantee seamless operation without disrupting existing services, **CampusFind will be configured to run on host port `8085`** (internally bound to container port `8080`). PostgreSQL will be mapped to host port `5433` (internally `5432`).

---

## 2. Technology Stack Matrix

| Layer / Concern | Technology Selection | Version | Justification |
| :--- | :--- | :--- | :--- |
| **Language** | Java (OpenJDK / Oracle JDK) | **21 LTS** | LTS release; modern Java features (records, switch expressions, virtual threads capability); matches host JDK `21.0.11`. |
| **Framework** | Spring Boot | **3.5.16** | Stable GA release, native Java 21 LTS support, Jakarta EE 10 baseline, robust ecosystem, supported through 2032. |
| **Web / MVC** | Spring MVC + Thymeleaf | Spring Boot 3.5.16 / Thymeleaf 3.1 | Clean server-side rendering, automatic HTML escaping, zero Node.js build dependencies. |
| **UI Framework** | Bootstrap + Bootstrap Icons | **5.3.3** | Responsive, mobile-friendly design without heavy client-side build steps. |
| **ORM / Data Access**| Spring Data JPA + Hibernate 6 | Jakarta Persistence 3.1 / Hibernate 6.6.53 | Standardized repository pattern, dynamic query specifications, transaction boundaries. |
| **Database (Prod/Dev)**| PostgreSQL | **16 Alpine** | Reliable relational database, ACID compliance, enterprise standard. |
| **Database (Test/Dev)**| H2 Database | **2.3.232** | Lightweight in-memory database for rapid local development and isolated test execution. |
| **Build & Packaging** | Apache Maven | **3.9.16** | Industry standard, matches host installed Maven; deterministic dependency resolution. |
| **Testing** | JUnit 5, Mockito, AssertJ, MockMvc | JUnit 5.11.4 / Mockito 5.14.2 | Comprehensive unit, slice, and integration test coverage (61 automated tests). |
| **Monitoring** | Spring Boot Actuator | Spring Boot 3.5.16 / Micrometer 1.15.12 | Standard health check endpoints (`/actuator/health`) for Docker and Kubernetes probes. |
| **Version Control** | Git & GitHub | Git 2.52.0 | Distributed version control with structured feature branching. |
| **Continuous Integration**| Jenkins | **2.568.2** | Running locally on port 8081; Declarative pipeline (`Jenkinsfile`). |
| **Container Engine** | Docker & Docker Compose | Engine 24+ / Compose v2 | Multi-stage container builds; local multi-container orchestration. |
| **Orchestration** | Kubernetes | 1.28+ | Declarative manifests for Deployment, Service, ConfigMap, and Secret. |

---

## 3. High-Level System Architecture

```
+-----------------------------------------------------------------------------------+
|                                  USER BROWSER                                     |
|               (Desktop / Laptop / Mobile View via Bootstrap 5.3 UI)               |
+-----------------------------------------+-----------------------------------------+
                                          | HTTP Request (Port 8085)
                                          v
+-----------------------------------------------------------------------------------+
|                        SPRING BOOT MONOLITHIC APPLICATION                         |
|                                                                                   |
|  +-----------------------------------------------------------------------------+  |
|  |                             PRESENTATION LAYER                              |  |
|  |  - DashboardController      - ItemWebController     - GlobalExceptionHandler|  |
|  |  - Thymeleaf View Resolvers - Form DTOs & Jakarta Validation Filters       |  |
|  +-------------------------------------+---------------------------------------+  |
|                                        | Calls Service Interface                  |
|                                        v                                          |
|  +-----------------------------------------------------------------------------+  |
|  |                                SERVICE LAYER                                |  |
|  |  - ItemService / ItemServiceImpl (Business Logic, Filter Composition)       |  |
|  |  - StatusTransitionService (State Machine Validator)                        |  |
|  |  - DashboardService (Statistics Aggregation)                                |  |
|  +-------------------------------------+---------------------------------------+  |
|                                        | Invokes Repositories (@Transactional)    |
|                                        v                                          |
|  +-----------------------------------------------------------------------------+  |
|  |                              PERSISTENCE LAYER                              |  |
|  |  - ItemRepository (JpaRepository, JpaSpecificationExecutor)                 |  |
|  |  - ItemHistoryRepository                                                   |  |
|  +-------------------------------------+---------------------------------------+  |
|                                        | JDBC / HikariCP                          |
+----------------------------------------|------------------------------------------+
                                         |
               +-------------------------+-------------------------+
               | (Profile: test)                                   | (Profile: prod/docker/k8s)
               v                                                   v
   +-----------------------+                           +-----------------------+
   |   H2 In-Memory DB     |                           |   PostgreSQL 16 DB    |
   | (Jenkins / Unit Test) |                           | (Port 5433:5432 Host) |
   +-----------------------+                           +-----------------------+
```

---

## 4. Domain Model & Database Schema

### 4.1 Entity-Relationship Design

```mermaid
erDiagram
    ITEM ||--o{ ITEM_HISTORY : "tracks transitions"
    
    ITEM {
        bigint id PK
        varchar(150) title
        varchar(50) category
        varchar(1000) description
        varchar(200) location
        varchar(20) report_type
        varchar(30) status
        varchar(200) custody_location
        varchar(100) reporter_name
        varchar(100) reporter_email
        varchar(20) reporter_phone
        timestamp date_event
        timestamp created_at
        timestamp updated_at
    }

    ITEM_HISTORY {
        bigint id PK
        bigint item_id FK
        varchar(30) previous_status
        varchar(30) new_status
        varchar(500) remarks
        varchar(100) changed_by
        timestamp changed_at
    }
```

### 4.2 Enumerations

#### 1. `ItemCategory`
- `ELECTRONICS` (Calculators, Laptops, Earbuds, Chargers, Smart Watches)
- `IDENTITY_CARDS` (Student College ID, Library Cards, Bus Passes)
- `BOOKS_STATIONERY` (Textbooks, Record Notebooks, Pencil Cases)
- `BAGS_WALLETS` (Backpacks, Pouches, Money Wallets)
- `KEYS` (Hostel Room Keys, Bike/Vehicle Keys, Locker Keys)
- `CLOTHING_ACCESSORIES` (Lab Coats, Jackets, Umbrellas, Spectacles)
- `OTHERS` (Uncategorized miscellaneous items)

#### 2. `ReportType`
- `LOST` (Reported missing by claimant/owner)
- `FOUND` (Discovered on campus and reported by finder)

#### 3. `ItemStatus`
- `REPORTED_LOST` (Active lost report awaiting matching/recovery)
- `REPORTED_FOUND` (Active found report held at custody point)
- `POTENTIALLY_FOUND` (Prospective match flagged; pending physical verification)
- `CLAIMED` (Claimant verified identity; pending final collection)
- `RETURNED` (Item physically reunited with rightful owner — Terminal State)
- `CANCELLED` (Withdrawn by reporter — Terminal State)
- `UNCLAIMED_DISPOSED` (Exceeded institutional retention period — Terminal State)

### 4.3 Database Schema Definition (PostgreSQL DDL)

```sql
-- Main items table
CREATE TABLE items (
    id BIGSERIAL PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    category VARCHAR(50) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    location VARCHAR(200) NOT NULL,
    report_type VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    custody_location VARCHAR(200),
    reporter_name VARCHAR(100) NOT NULL,
    reporter_email VARCHAR(100),
    reporter_phone VARCHAR(20),
    date_event TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexing for high-performance dashboard and search filtering
CREATE INDEX idx_items_status ON items(status);
CREATE INDEX idx_items_report_type ON items(report_type);
CREATE INDEX idx_items_category ON items(category);
CREATE INDEX idx_items_date_event ON items(date_event DESC);

-- Item lifecycle audit history
CREATE TABLE item_history (
    id BIGSERIAL PRIMARY KEY,
    item_id BIGINT NOT NULL REFERENCES items(id) ON DELETE CASCADE,
    previous_status VARCHAR(30) NOT NULL,
    new_status VARCHAR(30) NOT NULL,
    remarks VARCHAR(500),
    changed_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_history_item_id ON item_history(item_id);
```

---

## 5. Application Layer Architecture

### 5.1 Presentation Layer
- **`DashboardController`:** Handles GET `/` and `/dashboard`. Fetches aggregated statistics, category distributions, and latest reports to render `index.html`.
- **`ItemWebController`:** Handles GET `/items` (catalog with query criteria), GET `/items/{id}` (detail view), GET/POST `/items/report/lost`, GET/POST `/items/report/found`, and POST `/items/{id}/status` (status transition submission).
- **`GlobalExceptionHandler`:** Annotates with `@ControllerAdvice`. Catches:
  - `ResourceNotFoundException` -> renders `error/404.html`
  - `InvalidStatusTransitionException` -> redirects with user-friendly error flash message
  - `MethodArgumentNotValidException` -> returns validated form with localized field errors
  - `Exception` -> renders `error/500.html`

### 5.2 Service Layer
- **`ItemService` (Interface) & `ItemServiceImpl`:**
  - Manages transactional boundaries (`@Transactional`).
  - Implements dynamic search using JPA Specifications (`ItemSpecifications` matching title, description, category, type, and status).
  - Handles item creation, population of audit timestamps, and automated initial history creation.
- **`StatusTransitionService`:**
  - Enforces the strict transition state machine.
  - Validates `(currentStatus, targetStatus)` against the allowable transition set.
  - Generates immutable `ItemHistory` audit records upon valid state changes.
- **`DashboardService`:**
  - Executes optimized aggregate counts (`countByReportType`, `countByStatus`, `countByCategory`).

### 5.3 Persistence Layer
- **`ItemRepository`:** Extends `JpaRepository<Item, Long>` and `JpaSpecificationExecutor<Item>`. Custom JPQL queries for category grouping counts.
- **`ItemHistoryRepository`:** Extends `JpaRepository<ItemHistory, Long>`. Provides `findByItemIdOrderByChangedAtDesc(Long itemId)`.

---

## 6. DevOps Architecture & Pipeline Design

### 6.1 Multi-Stage Dockerfile Strategy
The containerization strategy utilizes multi-stage builds to produce a hardened, minimal production runtime:

1. **Stage 1 (Builder):** Uses `eclipse-temurin:21-jdk-alpine` to compile and package the jar via Maven caching layers.
2. **Stage 2 (Runtime):** Uses `eclipse-temurin:21-jre-alpine`, copies only the compiled JAR, creates a dedicated unprivileged user (`campusfind:campusfind`), exposes port `8080`, and executes using explicit memory limits.

```
+-------------------------------------------------------------------+
| DOCKER BUILD PROCESS                                              |
|                                                                   |
| Stage 1: Build Image (eclipse-temurin:21-jdk-alpine)              |
|          Copy pom.xml -> Download Dependencies                    |
|          Copy src/    -> Run 'mvn package -DskipTests'            |
|                                                                   |
| Stage 2: Runtime Image (eclipse-temurin:21-jre-alpine)            |
|          Create non-root group/user 'campusfind'                  |
|          Copy app.jar from Stage 1                                |
|          Expose Port 8080                                         |
|          USER campusfind                                          |
|          ENTRYPOINT ["java", "-jar", "app.jar"]                   |
+-------------------------------------------------------------------+
```

### 6.2 Docker Compose Topology
Orchestrates two coordinated services connected via an internal bridge network:
- **`postgres-db`:** PostgreSQL 16 image, configured with healthcheck (`pg_isready`), persistent volume `pgdata`, port exposed on `5433:5432`.
- **`campusfind-app`:** Built from local Dockerfile, depends on `postgres-db` with condition `service_healthy`, environment variables injecting database credentials, port exposed on `8085:8080`.

### 6.3 Kubernetes Architecture
Declarative Kubernetes manifests designed for local clusters (Minikube / Docker Desktop Kubernetes / Kind):
1. **`secret.yaml`:** Stores base64-encoded `POSTGRES_DB`, `POSTGRES_USER`, and `POSTGRES_PASSWORD`.
2. **`configmap.yaml`:** Stores application configuration flags: `SPRING_PROFILES_ACTIVE=k8s`, `SERVER_PORT=8080`, `DB_HOST=postgres-service`.
3. **`postgres-deployment.yaml` & `postgres-service.yaml`:** Single-replica PostgreSQL pod with `PersistentVolumeClaim` (PVC) and internal `ClusterIP` service.
4. **`campusfind-deployment.yaml`:** Replicated application pods (2 replicas) configured with:
   - Resource limits (CPU: 500m, Memory: 512Mi).
   - Liveness Probe: `HTTP GET /actuator/health/liveness` on port 8080.
   - Readiness Probe: `HTTP GET /actuator/health/readiness` on port 8080.
5. **`campusfind-service.yaml`:** `NodePort` service exposing the application externally on NodePort `30085` or `ClusterIP` with Ingress.

### 6.4 Jenkins Declarative Pipeline Workflow

```
+-----------------------------------------------------------------------------+
| JENKINS DECLARATIVE PIPELINE (Jenkinsfile)                                  |
+-----------------------------------------------------------------------------+
| Stage 1: Checkout SCM        -> Git clone from local/remote repository      |
| Stage 2: Environment Check   -> Log Java, Maven, Git tool versions          |
| Stage 3: Maven Compile       -> 'mvn clean compile'                         |
| Stage 4: Automated Testing   -> 'mvn test' (JUnit 5 + Mockito + H2 DB)      |
| Stage 5: Package Artifact    -> 'mvn package -DskipTests' (Produces JAR)    |
| Stage 6: Docker Build        -> 'docker build -t campusfind:latest .'       |
| Stage 7: Deployment Dry-Run  -> Validate K8s manifests ('kubectl apply --dry-run=client')
+-----------------------------------------------------------------------------+
| Post Actions:                                                               |
|   - ALWAYS: Archive JUnit test results ('target/surefire-reports/*.xml')    |
|   - SUCCESS: Log pipeline completion and ready artifact                     |
|   - FAILURE: Log failure details and prevent downstream deployment          |
+-----------------------------------------------------------------------------+
```

---

## 7. Port Allocation & Host Collision Resolution

| Service | Internal Port | Host Port | Status on Host / Notes |
| :--- | :--- | :--- | :--- |
| **Oracle Database 10g XE** | 8080 / 1521 | 8080 / 1521 | **Currently active** on host. Spring Boot default 8080 avoided. |
| **Jenkins Controller** | 8081 | 8081 | **Currently active** on host Windows service. |
| **CampusFind Web App** | 8080 (container) | **8085** (host) | Configured in `application.properties` and Docker port mapping. |
| **PostgreSQL 16** | 5432 (container) | **5433** (host) | Dedicated non-colliding host port mapping. |
| **Kubernetes NodePort** | 8080 (pod) | **30085** | Standard Kubernetes NodePort range (30000-32767). |
