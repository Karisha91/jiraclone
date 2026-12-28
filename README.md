# Jira Clone — Backend

The REST API of a project management app, with Java 21 and Spring Boot: workspaces, a board, live notifications, permissions and Stripe payments. The [React frontend](https://github.com/Karisha91/jiraclone-frontend) is in its own repository.

**[Open the live demo](https://jiraclone-frontend.vercel.app)** and choose **Try the demo**. You need no account. All visitors share the demo, and it starts fresh every night.

![A board with issues in four columns](docs/board.png)

![CI](https://img.shields.io/badge/CI-GitHub_Actions-2088FF?style=flat&logo=github-actions&logoColor=white)
![Java](https://img.shields.io/badge/Java_21-ED8B00?style=flat&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?style=flat&logo=spring&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-316192?style=flat&logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat&logo=docker&logoColor=white)
![Stripe](https://img.shields.io/badge/Stripe-635BFF?style=flat&logo=stripe&logoColor=white)

---

## Tech Stack

- Java 21
- Spring Boot 3.5
- Spring Security + JWT Authentication (role claims, `@PreAuthorize` RBAC)
- PostgreSQL / JPA / Hibernate
- WebSockets — STOMP / SockJS (real-time notifications)
- Stripe (Checkout Sessions, webhook signature verification)
- Cloudinary (avatar uploads)
- Bucket4j (rate limiting on auth endpoints)
- JavaMailSender / Mailtrap (transactional email — password reset, assignment notifications)
- Docker (multi-stage Dockerfile + docker-compose)
- Maven
- Railway (deployment)
- Neon PostgreSQL (production database)

---

## Architecture

```mermaid
flowchart LR
    Browser["React 19 frontend<br/>on Vercel"] -- "REST and WebSocket" --> API["Spring Boot 3.5<br/>on Railway"]
    API --> DB[("PostgreSQL<br/>on Neon")]
    API -- "payments" --> Stripe
    API -- "pictures" --> Cloudinary
    API -- "email" --> Mailtrap
```

A request passes the login check (JWT), a controller and a service. `WorkspaceAccess` is the one place that decides who may see or manage a workspace. Someone from outside gets the same 404 as for a workspace that does not exist.

---

## Key Features

- **Multi-tenant workspaces** — full CRUD, member invites/removal, workspace-scoped projects and dashboards
- **Kanban board** — drag-and-drop issue management with position-based ordering
- **Real-time notifications** — WebSocket push + persisted notification history
- **RBAC** — role-based access control enforced via `@PreAuthorize` and JWT role claims
- **Stripe billing** — FREE / PREMIUM / EXPIRED subscription tiers, Checkout Session flow, webhook verification
- **Audit logging** — tracked actions across issues, comments, and workspace changes
- **Rate limiting** — Bucket4j-backed protection on authentication endpoints
- **Email flows** — password reset (UUID token) and issue assignment notifications
- **Avatar uploads** — Cloudinary-backed profile photos
- **Paginated comments** — `Page<Comment>` backend with "load more" frontend pattern

---

## API Endpoints

### Auth
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/auth/register` | Register new user |
| POST | `/api/auth/login` | Login and receive JWT token |
| POST | `/api/auth/demo` | Open the shared demo account, without a password |
| POST | `/api/auth/forgot-password` | Request password reset email |
| POST | `/api/auth/reset-password` | Reset password via token |

### Workspaces
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/workspace` | Your workspaces |
| POST | `/api/workspace` | Create a workspace |
| GET, PUT, DELETE | `/api/workspace/{id}` | Read, change or delete one |
| POST, DELETE | `/api/workspace/{id}/members` | Add or remove a member |
| GET | `/api/workspace/{id}/projects` | Its projects |
| GET | `/api/workspace/{id}/issues` | Its issues |

### Projects
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/projects` | Create a project |
| GET, PUT, DELETE | `/api/projects/{id}` | Read, change or delete one |

### Issues
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/issues/project/{projectId}` | One page, with filters for status, priority and your own |
| GET | `/api/issues/{projectId}/board` | All issues of a project, for the board |
| POST | `/api/issues` | Create an issue |
| GET, PUT, DELETE | `/api/issues/{id}` | Read, change or delete one |
| PUT | `/api/issues/{id}/assign` | Assign it to a member |
| PATCH | `/api/issues/{id}/move` | Move it on the board |

### Comments
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/comments/{issueId}` | Get paginated comments by issue |
| POST | `/api/comments` | Add comment |
| DELETE | `/api/comments/{id}` | Delete comment (author-authorized) |

### Notifications
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/notifications` | Get notifications for user |
| PUT | `/api/notifications/{id}/read` | Mark one as read |
| WS | `/ws` (STOMP) | Real-time notification push |

### Billing (Stripe)
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/checkout` | Create Stripe Checkout session |
| POST | `/api/webhooks/stripe` | Stripe webhook (signature-verified) |

### Profile
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/users/me` | Your own account and plan |
| PUT | `/api/users/me/username` | Change username (JWT refresh) |
| PUT | `/api/users/me/change-password` | Change password (needs the old one) |
| POST | `/api/users/me/upload` | Upload avatar (Cloudinary) |
| DELETE | `/api/users/me` | Delete your account |

---

## The demo account

`DemoService` fills one example workspace and empties it again every night at 3:00, server time. If the server was asleep then, the next visitor gets a fresh one. The account has the ordinary `DEVELOPER` role and no known password. The server refuses to change its password, username or picture, or to delete it.

---

## Tests

```bash
./mvnw test
```

149 tests with JUnit 5 and Mockito. Most start the whole app with a real, temporary PostgreSQL, so they need no Docker and no database of your own. They check among other things that an outsider gets a 404 for everything in someone else's workspace, that nobody can make themselves an admin, that nobody can change the demo account, and that a database from an older version is brought up to date without losing rows.

GitHub Actions runs them on every pull request.

---

## Run it on your computer

Copy `.env.example` to `.env` first and fill in `SPRING_DATASOURCE_PASSWORD` and `JWT_SECRET`. The rest can stay empty: payments, pictures and emails then do not work.

**With Docker**

```bash
git clone https://github.com/Karisha91/jiraclone
cd jiraclone
cp .env.example .env
docker-compose up --build
```

**Without Docker**, with Java 21 and PostgreSQL: create an empty database called `jiraclone`, then

```bash
./mvnw spring-boot:run
```

The API is then on `http://localhost:8080`. Flyway makes the tables at the first start, from `src/main/resources/db/migration`.

---

## Environment Variables

| Variable | Description |
|----------|-------------|
| `SPRING_DATASOURCE_URL` | PostgreSQL connection URL |
| `SPRING_DATASOURCE_USERNAME` | Database username |
| `SPRING_DATASOURCE_PASSWORD` | Database password (required) |
| `JWT_SECRET` | Secret key for JWT signing, at least 32 characters (required) |
| `FRONTEND_URL` | Address of the frontend. Only this site may call the API, and links in emails go there |
| `CLIENT_IP_HEADER` | Only behind a proxy: the header in which the proxy puts the visitor's address, for the login limit. On Railway: `X-Real-IP`. Without it, everybody behind the proxy shares one limit |
| `STRIPE_SECRET_KEY` | Stripe API secret key |
| `STRIPE_WEBHOOK_SECRET` | Stripe webhook signing secret |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Cloudinary account |
| `MAIL_USERNAME` | SMTP username (Mailtrap) |
| `MAIL_PASSWORD` | SMTP password (Mailtrap) |

---

## Author

**Ivan Djurdjević** — Career changer from 14 years of retail management to full-stack development. Self-taught developer, building production-grade projects from the ground up.

[GitHub](https://github.com/Karisha91) · [LinkedIn](https://linkedin.com/in/ivandjurdjevic)