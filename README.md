# TeamFlow

A shared task board that knows which task waits for which, and shows the chain of tasks that decides when the project ends (the critical path).

**Live application:** `TODO: https://….onrender.com`
**API documentation (Swagger):** `TODO: https://….onrender.com/swagger-ui.html`

> The free hosting sleeps when nobody uses it. The first page after a break can take a minute or two to open.

**How to test it without an account:** press **Try the demo project** on the first page. It opens a private project with sample data; no password is needed. To test teamwork, register two accounts and add one to the project of the other on the **Team** tab.

![Board](docs/screenshots/board.png)

## Authors and contributions

| Student ID | GitHub | Contribution |
|---|---|---|
| 73687 | [73687](https://github.com/73687) | `TODO: what this person did, with links to Pull Requests` |
| 73399 | [vistula-team-project-73399](https://github.com/vistula-team-project-73399) | `TODO: what this person did, with links to Pull Requests` |

The first version of the code was prepared with an AI assistant (Claude), which the course rules allow. The features listed above were added by the authors in Pull Requests.

## What it does

- **Accounts:** registration, sign-in with JWT, one-click demo.
- **Projects and roles:** Viewer (reads), Member (works with tasks), Owner (manages the team and the project).
- **Tasks:** create, read, update, delete; drag and drop between columns; search, filters, paging; comments.
- **Dependencies:** a task cannot start before the tasks it waits for are done; circles are rejected.
- **Plan:** timeline with the critical path and the spare time of every other task.
- **Overview:** progress, overdue work, workload per person, weekly history, activity log.

| Plan with the critical path | Overview |
|---|---|
| ![Plan](docs/screenshots/plan.png) | ![Overview](docs/screenshots/overview.png) |
| **Task** | **Team** |
| ![Task](docs/screenshots/task.png) | ![Team](docs/screenshots/team.png) |
| **First page** | **Swagger** |
| ![First page](docs/screenshots/welcome.png) | ![Swagger](docs/screenshots/swagger.png) |

## Architecture

```mermaid
flowchart LR
    B["Browser<br/>HTML, CSS, JavaScript modules"] -- "JSON over HTTPS<br/>Authorization: Bearer JWT" --> S
    subgraph app["Spring Boot application (Docker, Render)"]
        S["Spring Security<br/>checks the JWT"] --> C["Controllers<br/>HTTP and validation"]
        C --> V["Services<br/>rules, roles, transactions"]
        V --> P["ExecutionPlanner<br/>critical path, plain Java"]
        V --> R["Repositories<br/>JPA and SQL"]
    end
    R --> D[("PostgreSQL (Neon)<br/>schema by Flyway")]
```

| Package | Responsibility |
|---|---|
| `auth` | accounts, passwords (BCrypt), JWT, demo data |
| `project` | projects, members, `ProjectAccess` (the only place that checks roles) |
| `task` | tasks, statuses, dependencies, comments |
| `analytics` | SQL reports, `ExecutionPlanner` |
| `activity` | history of changes |
| `common` | one error format, Swagger settings |

### Database

```mermaid
erDiagram
    users ||--o{ project_members : "belongs to"
    projects ||--|{ project_members : has
    projects ||--o{ tasks : contains
    users |o--o{ tasks : "is assigned"
    tasks ||--o{ task_dependencies : "waits (task_id)"
    tasks ||--o{ task_dependencies : "blocks (depends_on_id)"
    tasks ||--o{ comments : has
    users ||--o{ comments : writes
    projects ||--o{ activity_log : records
```

The full schema with constraints is in [V1__schema.sql](src/main/resources/db/migration/V1__schema.sql).

### Design decisions

| Problem | Decision | Price |
|---|---|---|
| Two people edit one task | `version` column (optimistic lock); the second one gets `409` instead of overwriting | the user has to reload |
| Two requests could create a circle together | the project row is locked with `SELECT … FOR UPDATE` before the check | dependency and status changes in one project run one at a time |
| Finding circles | recursive SQL query, `UNION` skips visited tasks | |
| Critical path | topological sort in Java, O(tasks + edges); walking all paths in SQL would grow exponentially | |
| Dependency between two projects | impossible at database level (composite foreign keys) | `project_id` is repeated in the link table |
| JPA or SQL | JPA saves single rows, SQL (`JdbcClient`) does joins and reports | two styles in one project |
| Sign-in | stateless JWT for 12 hours, so a restart signs nobody out | a token cannot be cancelled earlier; it is kept in `localStorage`, so the page uses a strict Content-Security-Policy and never inserts user text as HTML |
| Foreign project | `404`, not `403`: outsiders do not learn that it exists | |

### SQL worth looking at

- `DependencyRepository.dependsOn`: `WITH RECURSIVE`
- `AnalyticsRepository.summary`: `count(*) FILTER (WHERE …)`
- `AnalyticsRepository.workload`: window function `sum(…) OVER ()`
- `AnalyticsRepository.weeks`: `generate_series`, so empty weeks are shown too
- `TaskQueries`: optional filters and paging, one query for the whole board

## Run it locally

You need **JDK 17 or newer**. PostgreSQL and Docker are not needed for the first way.

**1. IntelliJ IDEA:** open the folder and run `src/test/java/pl/vistula/teamflow/LocalTeamFlow`. It starts a temporary PostgreSQL by itself; the data disappears when the program stops.

The same from a terminal with Maven: `mvn spring-boot:test-run`

**2. Docker, with data that stays:** `docker compose up --build`

Then open http://localhost:8080 (Swagger: http://localhost:8080/swagger-ui.html).

| Variable | Meaning |
|---|---|
| `DATABASE_JDBC_URL` | `jdbc:postgresql://HOST/DATABASE?user=USER&password=PASSWORD&sslmode=require` |
| `JWT_SECRET` | at least 32 random characters; without it users are signed out at every restart |
| `PORT` | 8080 by default |

## Tests

`mvn verify` starts a real PostgreSQL, applies the migrations and checks the application through HTTP: sign-in, roles, validation, filters, conflicts between two editors, circles (including two simultaneous requests), statistics and the demo. `ExecutionPlannerTest` checks the critical path algorithm separately. GitHub Actions runs everything for each Pull Request.

## API examples

```bash
URL=http://localhost:8080
TOKEN=$(curl -s -X POST $URL/api/auth/demo | sed 's/.*"token":"\([^"]*\)".*/\1/')

curl -s $URL/api/projects -H "Authorization: Bearer $TOKEN"
```
```json
[{"id":1,"name":"Online bookshop","description":"Launch the first version of the shop","role":"OWNER","totalTasks":9,"doneTasks":3}]
```
```bash
curl -s -X POST $URL/api/projects/1/tasks -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
     -d '{"title":"Print posters","priority":"LOW","estimateHours":2}'

curl -s -X PATCH $URL/api/tasks/5/status -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
     -d '{"status":"IN_PROGRESS","version":0}'
```
The last call answers with `409`, because another task has to be finished first:
```json
{"detail":"Finish \"Create catalogue pages\" first","instance":"/api/tasks/5/status","status":409,"title":"Conflict"}
```

| Method and path | Action |
|---|---|
| `POST /api/auth/register`, `/login`, `/demo`; `GET /api/auth/me` | accounts |
| `GET, POST /api/projects`; `GET, PUT, DELETE /api/projects/{id}` | projects |
| `GET, POST /api/projects/{id}/members`; `PUT, DELETE …/members/{userId}` | team |
| `GET, POST /api/projects/{id}/tasks` (`status`, `priority`, `assigneeId`, `overdue`, `q`, `page`, `size`) | list, create |
| `GET, PUT, DELETE /api/tasks/{id}`; `PATCH /api/tasks/{id}/status` | one task |
| `PUT, DELETE /api/tasks/{id}/dependencies/{blockerId}` | dependencies |
| `GET, POST /api/tasks/{id}/comments`; `DELETE …/comments/{commentId}` | comments |
| `GET /api/projects/{id}/stats`, `/plan`, `/activity` | analytics |

Status codes: `400` invalid data, `401` no or expired token, `403` the role is too weak, `404` not found or not yours, `409` conflict with a rule or another edit, `429` too many demo accounts.

## Deployment (Neon + Render, free plans)

1. **Database:** create a project at https://neon.com in the Frankfurt region. Press **Connect**, switch **Connection pooling** off, choose **Java** and copy the address that starts with `jdbc:postgresql://`.
2. **Application:** at https://render.com choose **New → Blueprint** and this repository. Render reads [render.yaml](render.yaml) and asks for `DATABASE_JDBC_URL`: paste the address from step 1.
3. Wait for the build, open the address and press **Try the demo project**. Flyway creates the tables at the first start.
4. Write the address at the top of this file.

The database is not on Render because free databases there expire after 30 days, and the application has to work until the final grade.

## Known limits

- The plan assumes unlimited people: independent tasks are drawn in parallel even if one person does both.
- The number of sign-in attempts is not limited, and email addresses are not verified.
- The board shows at most 200 tasks at once; filters find the rest.

The font Onest is used under the [SIL Open Font License](src/main/resources/static/fonts/OFL.txt).
