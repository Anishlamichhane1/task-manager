# Task Manager

A full-stack task manager with a REST API built on **Java 17 / Spring Boot 3**, **PostgreSQL**, and **JWT authentication**, plus a lightweight vanilla JavaScript frontend. Users sign up, log in, and manage their own tasks with deadlines, priorities, and statuses. Overdue tasks are flagged automatically.

**Live demo:** https://YOUR-APP.onrender.com  <!-- replace after deploying -->

> The free hosting tier sleeps when idle, so the first request can take ~30–60 seconds to wake up.

![screenshot](docs/screenshot.png) <!-- optional: add a screenshot after deploying -->

## Features

- Sign up and log in with email and password (BCrypt-hashed passwords, stateless JWT auth)
- Create, read, update, and delete tasks
- Deadlines, priorities (Low / Medium / High) and statuses (To do / In progress / Done)
- Filters: all, by status, **overdue**, **due this week**
- Sorting by deadline, priority, newest, or title
- Dashboard counts (to do, in progress, done, overdue)
- Every query is scoped to the logged-in user, so users can never see each other's tasks
- Input validation with clear JSON error responses (RFC 7807 problem details)
- 19 automated tests (unit + integration) run on every push via GitHub Actions

## Tech stack

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3 (Web, Data JPA, Security, Validation) |
| Database | PostgreSQL 16 (H2 in-memory for tests) |
| Auth | JWT (jjwt), BCrypt |
| Frontend | HTML, CSS, vanilla JavaScript (served by Spring Boot) |
| Testing | JUnit 5, MockMvc, AssertJ |
| CI / Deploy | GitHub Actions, Docker, Render, Neon |

## Architecture

```
 Browser (index.html + app.js)
        │  fetch() with "Authorization: Bearer <JWT>"
        ▼
 ┌───────────────────────── Spring Boot ─────────────────────────┐
 │ JwtAuthFilter ──► SecurityConfig (public vs. protected routes) │
 │        │                                                       │
 │ Controllers (HTTP only) ──► Services (business rules)          │
 │                                   │                            │
 │                           Repositories (Spring Data JPA)       │
 └───────────────────────────────────┬───────────────────────────┘
                                     ▼
                                PostgreSQL
                    users (1) ──────< (many) tasks
```

```
src/main/java/com/anish/taskmanager/
├── controller/   REST endpoints (AuthController, TaskController, HealthController)
├── service/      Business logic (AuthService, TaskService)
├── repository/   Database access (UserRepository, TaskRepository)
├── model/        JPA entities and enums (User, Task, Priority, TaskStatus)
├── dto/          Request/response records (never expose entities directly)
├── security/     JWT creation/validation, auth filter, security rules
└── exception/    Global error handling
src/main/resources/static/   Frontend (index.html, app.js, style.css)
```

## API

All `/api/tasks` endpoints require the header `Authorization: Bearer <token>`.

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/auth/register` | Create an account, returns a token |
| POST | `/api/auth/login` | Log in, returns a token |
| GET | `/api/tasks?filter=ALL&sort=priority` | List tasks. `filter`: `ALL`, `TODO`, `IN_PROGRESS`, `DONE`, `OVERDUE`, `DUE_THIS_WEEK`. `sort`: deadline (default), `priority`, `created`, `title` |
| GET | `/api/tasks/summary` | Counts by status plus overdue |
| GET | `/api/tasks/{id}` | Get one task |
| POST | `/api/tasks` | Create a task |
| PUT | `/api/tasks/{id}` | Update a task |
| DELETE | `/api/tasks/{id}` | Delete a task |
| GET | `/api/health` | Health check (public) |

Example:

```bash
# register
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Anish","email":"anish@example.com","password":"password123"}'

# create a task (use the token from the response above)
curl -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{"title":"Finish portfolio","dueDate":"2027-01-05","priority":"HIGH"}'
```

## Running locally

**Prerequisites:** Java 17+, and either Docker or a local PostgreSQL install.

```bash
# 1. Start PostgreSQL (or create a database "taskmanager" with user/password "taskmanager")
docker compose up -d

# 2. Run the app (the Maven wrapper downloads Maven for you)
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run

# 3. Open http://localhost:8080
```

Run the tests (no database needed, they use in-memory H2):

```bash
./mvnw test
```

### Configuration

| Environment variable | Default (local) | Purpose |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/taskmanager` | JDBC URL |
| `DATABASE_USERNAME` | `taskmanager` | DB user |
| `DATABASE_PASSWORD` | `taskmanager` | DB password |
| `JWT_SECRET` | dev-only value | Base64 secret, **must** be set in production (`openssl rand -base64 48`) |
| `JWT_EXPIRATION_MINUTES` | `1440` | Token lifetime (24 h) |
| `APP_TIMEZONE` | `America/Chicago` | Time zone used to decide what "today" is |
| `PORT` | `8080` | HTTP port (set automatically by Render) |

## Deploying for free (Render + Neon)

**1. Database on Neon** (free PostgreSQL that doesn't expire)
1. Sign up at https://neon.tech and create a project.
2. On the dashboard, open **Connect** and copy the connection details: host, database, user, password.
3. Build the JDBC URL from them:
   `jdbc:postgresql://<host>/<database>?sslmode=require`
   (Neon shows a `postgresql://user:password@host/db` string; Java needs the `jdbc:` form with user and password passed separately.)

**2. App on Render**
1. Push this repo to GitHub.
2. Sign up at https://render.com, then **New → Web Service** and connect the repo.
3. Render detects the `Dockerfile`. Choose the **Free** instance type.
4. Under **Environment**, add `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `JWT_SECRET`, and optionally `APP_TIMEZONE`.
5. Set **Health Check Path** to `/api/health`.
6. Click **Create Web Service**. The first build takes a few minutes. Your app will be at `https://<name>.onrender.com`.

Hibernate creates the tables automatically on first start.

## Design decisions

- **Stateless JWT instead of sessions:** the server keeps no login state, so it scales horizontally and works the same for a browser or any API client.
- **DTOs instead of returning entities:** controls exactly what JSON goes out (no password hash leaks) and decouples the API from the database schema.
- **Ownership checks in the query** (`findByIdAndOwnerId`): another user's task returns 404, not 403, so ids can't be probed.
- **Injected `Clock`:** "today" is a dependency, so tests pin the date and the overdue logic is deterministic.
- **Composite index on `(owner_id, due_date)`:** matches the most common query, "my tasks ordered by deadline".

## Possible improvements

- Flyway migrations instead of `ddl-auto=update`
- Refresh tokens and logout-everywhere
- Pagination for large task lists
- Tags/categories and search
- Email reminders for upcoming deadlines (scheduled job)

## License

MIT
