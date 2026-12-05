# Apex Connect

Friends and chat system for the [NEX App](https://github.com/nerotvlive/nex-app).

> **Status:** in development for a closed beta.

## Features (planned)

- Sign-in with the Minecraft account, without a separate registration and without the server ever
  seeing Microsoft tokens
- Friends: requests, accept/decline, blocking, online status and "currently playing …"
- Direct messages, groups later
- Small files stay in the chat for 14 days
- Large files go directly from device to device (WebRTC) and resume after restarts
- Sharing content (modpacks, mods, instances …) as cards with an "install" button

Details: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)

## Modules

| Module | Artifact | Content |
|---|---|---|
| `protocol` | `com.zyneonstudios.apex:apex-connect-protocol` (GitHub Packages, Java 21) | Data types shared by server and clients |
| `server` | `apex-connect-server.jar` | Spring Boot server |

## Documentation

| Document | Content |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Architecture and decisions |
| [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) | Local setup (Windows 11 with Docker Desktop), build, tests |
| [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) | Server installation with `deploy/install.sh`, administration with `apexctl` |
| [docs/NEX_INTEGRATION.md](docs/NEX_INTEGRATION.md) | Hand-over for integrating Apex Connect into the NEX App |

## Quick start

```bash
./gradlew build                 # compile, test, Javadoc (Docker needed for integration tests)
./gradlew :server:bootRun       # run locally on http://localhost:8080
```

Server installation: `sudo deploy/install.sh --domain connect.example.com --email you@example.com`
on Debian or Ubuntu. Details in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

## API

| Endpoint | Purpose |
|---|---|
| `POST /v1/auth/challenge` | Start a login, returns a `serverId` for Mojang's `join` |
| `POST /v1/auth/verify` | Finish the login after `join`, returns tokens |
| `POST /v1/auth/refresh` | Exchange a refresh token for new tokens |
| `POST /v1/auth/logout` | End the session of a refresh token |
| `GET /v1/auth/sessions`, `DELETE /v1/auth/sessions/{id}` | List and end your sessions |
| `GET /v1/me`, `GET/PATCH /v1/me/settings` | Your profile and privacy settings |
| `POST /v1/me/export`, `DELETE /v1/me` | Data export (ZIP) and account deletion |
| `GET /v1/friends`, `POST /v1/friends/requests`, `…/{uuid}/accept`, `…/{uuid}/decline`, `DELETE /v1/friends/{uuid}` | Friends and requests |
| `GET /v1/blocks`, `PUT/DELETE /v1/blocks/{uuid}` | Blocks |
| `GET /v1/conversations`, `POST /v1/conversations/direct` | Conversations |
| `GET/POST /v1/conversations/{id}/messages`, `PATCH/DELETE /v1/messages/{id}`, `POST …/read` | Messages and read state |
| `POST /v1/conversations/{id}/attachments`, `GET /v1/attachments/{id}`, `POST …/link` | Attachments (14 days) |
| `GET /v1/ws` | WebSocket for events, typing and token renewal |
| `POST /v1/reports`, `GET /v1/mod/reports`, `POST /v1/mod/reports/{id}/resolve` | Reports |
| `GET/POST /v1/mod/bans`, `POST /v1/mod/bans/{id}/lift` | Bans (moderators) |
| `GET/PUT /v1/admin/access/mode` | Access mode `allowlist` or `open` (admins) |
| `GET /v1/admin/access/allowlist`, `PUT/DELETE …/{uuid}` | Allowlist (admins) |
| `PUT /v1/admin/users/{uuid}/role` | Change a user's role (admins) |
| `GET /v1/admin/audit` | Audit log (admins) |

The full planned API is in the [architecture document](docs/ARCHITECTURE.md#6-rest-api-v1).
