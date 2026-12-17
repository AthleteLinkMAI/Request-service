# AthleteLink Request Service

The request service (formerly the core service) manages sports and activity requests, the games that users organize. An organizer creates a game with a sport, a date, a number of places and rounds, and a place on the map, stored as a PostGIS point so that players can search for games nearby. Players join; the organizer accepts or rejects them, can kick them, opens and closes registration, edits, cancels or starts the game. A game that was not started on time gets email reminders and is deleted two days after its date.

## Place in the architecture

See the [architecture diagram](https://gitlab.com/team-anonyms/athelete-link/documentation/-/blob/main/images/project-architecture.png), the [database scheme](https://gitlab.com/team-anonyms/athelete-link/documentation/-/blob/main/images/project-database-scheme.png) and the [documentation repository](https://gitlab.com/team-anonyms/athelete-link/documentation).

| Talks to | How | What for |
|---|---|---|
| API gateway | HTTP, incoming | The gateway forwards `/requests/...` and `/sports` and passes the caller as the `X-User-Id` header |
| Auth service | Kafka `users.to.create`, `users.to.update`, `users.to.delete` | Keeps the users' emails to send them reminders |
| Game service | Kafka `activity.requests.changes` (out) | A started game with its sport, number of rounds and participants |
| Game service | Kafka `game.replies` (in) | The new status of a game after its results, for example completed |
| Chat service | Kafka `request.participant.changes` | A user joined or left a game, so the game chat knows its members |
| Notification service | Kafka `notification.messages` | Reminder emails to organizers |
| PostGIS | own database | Sports, activity requests, participants, user emails, outbox |

Outgoing events are first written to the `outbox_events` table in the same transaction as the change, then published to Kafka by a background job, so an event is not lost while Kafka is unavailable.

## API

All paths start with `/api/v1`. The full contract is in Swagger UI (see below).

- `GET /sports` lists the sports
- `GET /requests?lat=...&lon=...&radius=...` searches planned games nearby (radius in metres, 5000 by default; optional `sportId`, `startDate`, `endDate`), `POST /requests` creates a game
- `GET /requests/{id}`, `PUT /requests/{id}`, `GET /requests/users/{userId}` (games of a user)
- `POST /requests/{id}/join`, `/leave`, `/cancel`, `/start`, `/registration/open`, `/registration/close`, `/kick/{targetUserId}`
- `GET /requests/{requestId}/join-requests`, `POST /requests/{requestId}/join-requests/{participantId}/decision` for the organizer

## Run locally

You need JDK 25, Maven 3.9 or newer and Docker.

1. Start PostGIS (`localhost:5432`, user `user`, password `password`, database `request_db`) and Kafka (`localhost:9092`):

   ```sh
   docker compose up -d
   ```

   If another service's compose already runs Kafka on port 9092, start only the database: `docker compose up -d request-db`.

2. Run the service on the port the gateway expects (the default `8081` is the auth service's port in the whole application):

   ```sh
   SERVER_PORT=8083 mvn spring-boot:run
   ```

   In PowerShell: `$env:SERVER_PORT = "8083"; mvn spring-boot:run`. In IntelliJ IDEA, put the variable into the run configuration.

3. Open Swagger UI at http://localhost:8083/api/v1/swagger. Without the gateway, send the caller's id yourself in the `X-User-Id` header. Health and metrics are at `/api/v1/actuator/health` and `/api/v1/actuator/prometheus`.

Flyway creates the tables and the list of sports on start from `src/main/resources/db/migration`.

| Variable | Default | Meaning |
|---|---|---|
| `SERVER_PORT` | `8081` | HTTP port; the gateway and the compose of the whole application use `8083` |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/request_db` | JDBC URL of the database |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | `user`, `password` | Database credentials |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka |

Logs go to the console and to `/logs/athletelink-request-service.log`; set `LOGGING_FILE_NAME` to write them elsewhere.

Run the tests with `mvn test`. The repository tests start PostGIS with Testcontainers and are skipped when Docker is not running.

### Monitoring (optional)

`docker compose -f observability/compose.yaml up -d` starts Prometheus (http://localhost:9090), Grafana (http://localhost:3000), Loki and Alloy. Prometheus scrapes the service on host port 8081, so run it on the default port for this. Alloy reads the log file from `D:/logs`; change the volume in `observability/compose.yaml` if your logs are elsewhere.

## CI/CD

[.gitlab-ci.yml](.gitlab-ci.yml) runs `mvn test` in merge requests and in `main`. In `main` it then builds the image `kekishev/athlete-link-request-service:latest` and pushes it to Docker Hub. Then `deploy-job` runs automatically: it pulls that image on the server and recreates only `core-service` (the service keeps its old name in the compose file). The job needs the GitLab variables `DOCKERHUB_LOGIN`, `DOCKERHUB_PASSWORD`, `SSH_REMOTE_HOST` and `SSH_PRIVATE_KEY` (see the [documentation repository](https://gitlab.com/team-anonyms/athelete-link/documentation#gitlab-cicd-variables)).
