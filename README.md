# CampusFind – Campus Lost & Found Management System

A web-based campus lost and found management platform that helps students report missing belongings, submit found items, and track item recovery through a centralized system.

CampusFind provides role-based access for students and administrators, evidence-based item matching, verification workflows, and audit history to make campus item recovery more organized and transparent.

## Key Features

### Student Features
- Student registration, login, and secure authentication.
- Report lost and found items.
- Browse and search reported items.
- Filter and paginate item listings.
- View item details and potential matches.
- Track personal reports and their status.

### Administrator Features
- Dedicated administrator dashboard.
- Review and verify reported items.
- Manage item status and recovery workflows.
- Monitor pending verification activities.
- Maintain item activity and audit history.

### Smart Item Matching
- Deterministic, explainable matching mechanism.
- Considers item category, location, time, brand, color, and distinguishing features.
- Displays potential matches to support manual verification.
- Matching scores are advisory and do not independently establish ownership.

### Security
- Spring Security authentication and authorization.
- Role-based access control (STUDENT and ADMIN).
- BCrypt password hashing.
- CSRF protection.
- Secure session management.
- Server-side authorization for administrative operations.
- Secure image upload validation and filename handling.
- Administrator provisioning through environment variables.

## Technology Stack

| Category | Technologies |
|---|---|
| Backend | Java 21, Spring Boot 3.5.16 |
| Frontend | Thymeleaf, HTML, CSS |
| Security | Spring Security, BCrypt |
| Database | PostgreSQL 16, H2 for testing |
| ORM | Spring Data JPA, Hibernate |
| Build Tool | Maven |
| Containerization | Docker, Docker Compose |
| CI/CD | Jenkins |
| Testing | JUnit, Spring Boot Test |

## System Architecture

```text
             Student / Administrator
                       |
                       v
                Web Interface
             (Thymeleaf + CSS)
                       |
                       v
              Spring Boot Backend
                       |
          +------------+------------+
          |            |            |
          v            v            v
     Security      Item Service   Dashboard
     & RBAC        & Matching     Analytics
          |            |            |
          +------------+------------+
                       |
                       v
                Spring Data JPA
                       |
                       v
                  PostgreSQL
```

## DevOps Implementation

### Docker
- Containerized Spring Boot application.
- PostgreSQL database container.
- Docker Compose for multi-container deployment.
- Persistent database storage through Docker volumes.
- Environment-based configuration for sensitive credentials.

### Jenkins CI Pipeline
The project includes a Jenkins pipeline to automate the build and verification process.

Pipeline activities include:
1. Source synchronization.
2. Java and Maven environment verification.
3. Maven compilation.
4. Automated test execution.
5. Docker image build.
6. Pipeline result reporting.

**Latest verification:** Jenkins Build #9 completed successfully.

## Application Screenshots

Add your actual application screenshots in the `screenshots/` directory.

| Student Dashboard | Administrator Dashboard |
|---|---|
| ![Student Dashboard](screenshots/student-dashboard.png) | ![Admin Dashboard](screenshots/admin-dashboard.png) |

| Login Page | Registration Page |
|---|---|
| ![Login](screenshots/login.png) | ![Registration](screenshots/register.png) |

## Getting Started

### Prerequisites
- Java 21
- Maven 3.9+
- Docker Desktop
- Git

### 1. Clone the Repository

```bash
git clone https://github.com/324103210046jnapika/CampusFind.git
cd CampusFind
```

### 2. Configure Environment Variables

Create your local environment file from the example:

```powershell
Copy-Item .env.example .env
```

Edit `.env` and configure your own secure values:

```properties
POSTGRES_DB=campusfind_db
POSTGRES_USER=campusfind_user
POSTGRES_PASSWORD=YOUR_SECURE_DATABASE_PASSWORD

APP_HOST_PORT=8085
DB_HOST_PORT=5433

ADMIN_EMAIL=admin@campusfind.edu
ADMIN_PASSWORD=YOUR_SECURE_ADMIN_PASSWORD
ADMIN_NAME=Campus Recovery Administrator
ADMIN_STAFF_ID=ADMIN-001
```

**Important:** Never commit `.env` or share your actual passwords.

### 3. Start the Application

```bash
docker compose up -d --build
```

### 4. Access CampusFind

| Service | URL |
|---|---|
| CampusFind Application | http://localhost:8085 |
| Health Check | http://localhost:8085/actuator/health |
| Jenkins | http://localhost:8081 |

### 5. Stop the Application

```bash
docker compose stop
```

Use `docker compose start` to restart stopped containers.

## Testing

Run the automated test suite:

```bash
mvn clean test
```

The project has successfully passed **112 automated tests across 11 test suites** in the verified test run.

Tests cover application functionality, repositories, services, dashboard operations, and authentication/security behavior.

## Project Structure

```text
CampusFind/
├── src/
│   ├── main/
│   │   ├── java/com/campusfind/
│   │   │   ├── config/
│   │   │   ├── controller/
│   │   │   ├── dto/
│   │   │   ├── entity/
│   │   │   ├── enums/
│   │   │   ├── repository/
│   │   │   ├── security/
│   │   │   └── service/
│   │   └── resources/
│   │       ├── static/
│   │       ├── templates/
│   │       └── application.properties
│   └── test/
├── Dockerfile
├── docker-compose.yml
├── Jenkinsfile
├── pom.xml
├── .dockerignore
├── .gitignore
└── .env.example
```

## Future Enhancements
- Email notifications for potential item matches.
- Advanced search and filtering.
- Improved item recovery analytics.
- Notification workflow for verified item recovery.

## Author

**Elaprolu Jnapika Chowdary**

B.Tech – Computer Science and Engineering

- GitHub: [324103210046jnapika](https://github.com/324103210046jnapika)
- Project Repository: [CampusFind](https://github.com/324103210046jnapika/CampusFind)

---

*CampusFind – Making campus lost and found management simpler, safer, and more organized.*