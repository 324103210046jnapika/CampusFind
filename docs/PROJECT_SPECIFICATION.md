# CampusFind — Project Specification & Functional Requirements
**System Title:** Campus Lost & Found Management System  
**Academic Target:** III B.Tech Computer Science & Engineering (CSE) — DevOps Case Study & Laboratory Demonstration  
**Document Version:** 1.0.0 (Phase 0 Planning)  
**Date:** October 2026  

---

## 1. Executive Summary & Purpose

In college campuses, students, faculty, and administrative staff frequently misplace personal belongings such as student identity cards, electronic gadgets, calculators, laboratory record books, keys, and wallets. Existing mechanisms in most colleges rely on fragmented physical noticeboards, unofficial WhatsApp/Telegram groups, or informal queries at security gates. This leads to lost property remaining unclaimed, high administrative overhead, and poor recovery rates.

**CampusFind** is designed as a centralized, secure, database-backed web application and an end-to-end DevOps case study. The application provides an intuitive platform to report lost and found items, track item status transitions, filter items by category/location, and display administrative dashboard metrics.

Beyond software functionality, **CampusFind serves as a practical, production-aligned DevOps case study** demonstrating how modern software engineering practices—version control, continuous integration, automated testing, containerization, container orchestration, and health monitoring—are integrated into a cohesive delivery pipeline.

---

## 2. Course Syllabus Mapping (III B.Tech CSE — DevOps)

The project is structured to directly align with the standard university curriculum for **DevOps (III B.Tech CSE)**:

| Syllabus Module / Unit | Syllabus Concepts | Implementation in CampusFind |
| :--- | :--- | :--- |
| **Unit 1: Version Control Systems** | Git fundamentals, distributed repositories, branching strategies, commit discipline, GitHub remote collaboration. | Local Git repository with feature-branching workflow, structured commit messages, `.gitignore` tailored for Java/Maven/IDE, and GitHub remote origin integration. |
| **Unit 2: Build Automation & Dependency Management** | Build lifecycles, project object models (POM), dependency scoping, plugins, compilation, packaging. | Apache Maven 3.9+ lifecycle (`validate`, `compile`, `test`, `package`). Clean dependency management without bloated dependencies; reproducible build artifact (`.jar`). |
| **Unit 3: Automated Testing & Continuous Quality Assurance** | Unit testing, test automation, mocking, integration testing, quality gates. | JUnit 5 test suite, Mockito for service mocks, Spring MockMvc for controller integration, DataJpaTest for persistence verification, and H2 in-memory DB for rapid test execution. |
| **Unit 4: Continuous Integration & Continuous Delivery (CI/CD)** | Jenkins architecture, Declarative Pipelines (`Jenkinsfile`), automated build triggers, test execution gates, post-build notifications. | Jenkins pipeline running on local Jenkins instance (port 8081). Pipeline stages: Checkout -> Compile -> Test -> Package -> Container Build -> Health Verification. Strict pipeline gate preventing deployment on test failure. |
| **Unit 5: Containerization with Docker** | Virtualization vs. Containerization, Dockerfile instructions, multi-stage builds, image optimization, Docker Compose. | Multi-stage Dockerfile utilizing Eclipse Temurin JRE 21 with non-root security. Docker Compose file orchestrating the Spring Boot application and a dedicated PostgreSQL 16 database. |
| **Unit 6: Container Orchestration with Kubernetes** | Pods, Deployments, Services (ClusterIP, NodePort), ConfigMaps, Secrets, rolling updates, self-healing. | Declarative Kubernetes manifests (`deployment.yaml`, `service.yaml`, `configmap.yaml`, `secret.yaml`). Readiness and liveness probes tied to application health endpoints. |
| **Unit 7: Operational Monitoring & Health Checks** | System health, operational readiness, metrics, graceful degradation. | Spring Boot Actuator (`/actuator/health`, `/actuator/info`) utilized by container engines and Kubernetes orchestrator for automated lifecycle management. |

---

## 3. User Personas & Scenarios

### Persona 1: Student / Faculty (Claimant or Reporter)
- **Scenario A (Lost Item):** A student leaves their scientific calculator in the Central Library. They access the CampusFind dashboard, fill out a "Report Lost Item" form specifying item details, category, lost location, approximate time, and contact instructions.
- **Scenario B (Found Item):** A student discovers an identity card in the cafeteria. They access "Report Found Item", enter details, select the current physical custody point (e.g., Security Gate 1), and submit.
- **Scenario C (Browse/Search):** A student browses reported items, filters by category "Electronics" and status "REPORTED_FOUND", locates their calculator, and views the custodian contact/location.

### Persona 2: Campus Security / Department Office Staff (Custodian)
- **Scenario A (Status Update):** Security staff receives an inquiry, verifies ownership, updates the item status from `REPORTED_FOUND` to `CLAIMED` and subsequently to `RETURNED`.
- **Scenario B (Audit):** Staff reviews the dashboard to monitor unresolved items and campus hotspots where belongings are frequently misplaced.

---

## 4. Functional Requirements

### FR-1: Dashboard & Statistical Summary
- **FR-1.1:** The dashboard must display total items recorded, total lost items, total found items, and total resolved (returned) items.
- **FR-1.2:** The dashboard must show a breakdown of items by category (Electronics, Identity/Access Cards, Books/Stationery, Bags/Wallets, Keys, Personal Accessories, Others).
- **FR-1.3:** The dashboard must show the latest 5 reported items with clickable links to their detail views.
- **FR-1.4:** The dashboard must provide prominent call-to-action buttons: "Report Lost Item" and "Report Found Item".

### FR-2: Lost Item Reporting
- **FR-2.1:** User can report a lost item via a dedicated, validated form.
- **FR-2.2:** Required fields: Item Title, Category, Description, Lost Location, Approximate Date/Time Lost, Reporter Contact Name, Reporter Email or Phone.
- **FR-2.3:** System assigns initial status: `REPORTED_LOST`.
- **FR-2.4:** Form validation enforces character limits, mandatory fields, and reasonable past date constraints (cannot report lost in the future).

### FR-3: Found Item Reporting
- **FR-3.1:** User can report a found item via a dedicated, validated form.
- **FR-3.2:** Required fields: Item Title, Category, Description, Found Location, Date/Time Found, Physical Custody Location (e.g., "Library Desk", "Main Security Booth", "CSE Dept Office").
- **FR-3.3:** Optional fields: Finder Contact Name, Finder Email.
- **FR-3.4:** System assigns initial status: `REPORTED_FOUND`.
- **FR-3.5:** Form validation enforces valid input and disallows future timestamps.

### FR-4: Item Catalog & Search/Filter
- **FR-4.1:** Users can browse all reported items in a paginated table/card view.
- **FR-4.2:** Filter by **Report Type**: All, Lost, Found.
- **FR-4.3:** Filter by **Category**: All, Electronics, Cards, Books, Bags, Keys, Accessories, Others.
- **FR-4.4:** Filter by **Status**: All, Reported Lost, Reported Found, Claimed, Returned, Closed.
- **FR-4.5:** Keyword search across Item Title, Description, and Location.
- **FR-4.6:** Reset filters button to clear active search criteria.

### FR-5: Item Details & Activity Timeline
- **FR-5.1:** Detail page displaying full item attributes, reported timestamps, current status badge, location, and custody information.
- **FR-5.2:** Status change history/timeline displaying the sequence of transitions, timestamp, and transition notes.
- **FR-5.3:** Contextual action button allowing authorized status transitions based on current state.

### FR-6: Status State Machine & Lifecycle Transitions
Items must follow a strict, deterministic state transition model to prevent invalid data states:

```
[LOST ITEM FLOW]
REPORTED_LOST ──> POTENTIALLY_FOUND ──> RETURNED (Terminal)
              └──> CANCELLED (Terminal)

[FOUND ITEM FLOW]
REPORTED_FOUND ──> CLAIMED ──> RETURNED (Terminal)
               └──> DISPOSED / DONATED (Terminal)
```

#### Valid Transition Matrix:
| Current Status | Allowed Target Status | Trigger / Condition |
| :--- | :--- | :--- |
| `REPORTED_LOST` | `POTENTIALLY_FOUND` | Potential match identified or claimed to be seen |
| `REPORTED_LOST` | `RETURNED` | Owner recovered item directly |
| `REPORTED_LOST` | `CANCELLED` | Reporter withdrew report (false alarm or resolved outside) |
| `POTENTIALLY_FOUND` | `RETURNED` | Verification confirmed and handed over |
| `POTENTIALLY_FOUND` | `REPORTED_LOST` | Match verification failed, item returned to search pool |
| `REPORTED_FOUND` | `CLAIMED` | Owner verified identity and ownership |
| `REPORTED_FOUND` | `UNCLAIMED_DISPOSED`| Exceeded campus retention policy (e.g. 90 days) |
| `CLAIMED` | `RETURNED` | Physical item successfully handed over to verified claimant |
| `CLAIMED` | `REPORTED_FOUND` | Claim disputed or invalidated during pickup verification |

*Attempting any invalid transition (e.g., `RETURNED` -> `REPORTED_LOST`) must be rejected with a descriptive business exception and user-facing error message.*

### FR-7: Error Handling & User Feedback
- **FR-7.1:** Client-side and server-side validation on all forms.
- **FR-7.2:** Descriptive error alerts upon invalid submissions without losing previously entered form data.
- **FR-7.3:** Global exception handling for 404 (Item Not Found), 400 (Bad Request / Invalid Transition), and 500 (Internal Server Error) with user-friendly error views.
- **FR-7.4:** Flash messages confirming successful operations (e.g., "Item reported successfully!", "Status updated to CLAIMED").

---

## 5. Non-Functional Requirements

| ID | Category | Requirement Description |
| :--- | :--- | :--- |
| **NFR-1** | **Privacy & Security** | Sensitive personal data (such as national ID numbers, bank details, or home addresses) shall not be collected. Contact numbers are optional and only visible in designated contact sections. Cross-Site Scripting (XSS) prevention via Thymeleaf automatic HTML escaping. Cross-Site Request Forgery (CSRF) protection enabled. |
| **NFR-2** | **Performance & Footprint** | Application startup time < 10 seconds. Memory consumption < 512 MB heap in container runtime. Response time for search and dashboard queries < 150 ms under local test conditions. |
| **NFR-3** | **Portability & Isolation** | Application must execute identically in standard local JVM, Docker container, and Kubernetes cluster without source code modification, driven entirely by environment configuration. |
| **NFR-4** | **Reliability & Resilience** | Graceful shutdown handling. Clean database migrations/initialization. Liveness and readiness endpoints responding within 200 ms. |
| **NFR-5** | **Demonstrability & Viva Suitability** | Simple setup using standard tools. Clear logs explaining application and container operations. Reproducible builds with zero hidden dependencies. |

---

## 6. Out-of-Scope Items (Intentional Architectural Boundaries)

To maintain focus on the core DevOps learning objectives and prevent project derailment:
1. **No Artificial Intelligence / Computer Vision / Facial Recognition:** AI adds fragile native dependencies, requires GPU/cloud inference, and obscures core DevOps competencies.
2. **No Monetary Payment Gateways:** Campus lost and found systems do not involve commercial transactions.
3. **No External SMS / Push Notification Integrations:** Third-party paid APIs create external dependencies that fail offline or without internet access during lab evaluations.
4. **No Complex Multi-Tenant Cloud Architecture:** CampusFind targets single-campus college deployment.

---

## 7. Acceptance Criteria for Phase 0
- [x] Project root confirmed strictly as `D:\CampusFind`.
- [x] Host environment inspected for development and DevOps toolchains.
- [x] Detailed mapping to III B.Tech CSE DevOps curriculum defined.
- [x] Functional requirements, state machine, and boundaries documented.
- [x] Phase 0 planning documents created without touching source code or disruptive installations.
