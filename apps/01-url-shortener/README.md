# Linksmith — URL Shortener

Project 01 of [System Design Lab](../../README.md). An original URL shortener with a Spring Boot REST API, PostgreSQL storage, a React + TypeScript interface, Docker Compose, and Kubernetes manifests. **V1:** caching, analytics, and public access control are deliberately deferred.

## Interview revision

- [Crisp interview notes and deep dives](docs/interview-revision.md): requirements, estimation, HLD, sequences, and senior interview follow-ups.
- [Implementation architecture](docs/architecture.md): V1 design and trade-offs.

## Start locally (Docker Compose)

Prerequisites: Docker Engine / Docker Desktop with Compose v2 and Python 3 for smoke tests. No local Java, Maven, Node, or PostgreSQL installation is required to run the containers.

```bash
cd apps/01-url-shortener
docker compose up -d --build --wait
docker compose ps
```

Open **http://localhost:8080**. Create a generated link or optional custom alias, choose an expiration, copy the result, then follow it in a new tab. The application saves recent links only in the current browser.

```bash
python3 tests/smoke.py
docker compose logs -f api
docker compose down
```

`docker compose down` preserves the database volume. Running `docker compose down -v` deletes the stored links; do not use it when keeping data matters. GitHub Actions CI runs with its own disposable database.

## Deploy on a local Kind Kubernetes cluster

Prerequisites: Docker, Kind, kubectl. From **apps/01-url-shortener**:

```bash
# Stop Compose first if port 8080 is occupied.
docker compose down
kind create cluster --name system-design-lab
docker build -t url-shortener-api:0.1.0 backend
docker build -t url-shortener-ui:0.1.0 frontend
kind load docker-image url-shortener-api:0.1.0 url-shortener-ui:0.1.0 --name system-design-lab
kubectl apply -k k8s
kubectl -n url-shortener rollout status statefulset/postgres --timeout=180s
kubectl -n url-shortener rollout status deployment/api --timeout=240s
kubectl -n url-shortener rollout status deployment/ui --timeout=180s
kubectl -n url-shortener get pods,svc,pvc
kubectl -n url-shortener port-forward svc/ui 8080:8080
```

Leave the port-forward running, visit http://localhost:8080, and execute `python3 tests/smoke.py` in a second terminal. There are two stateless API replicas, one UI replica, and a PostgreSQL StatefulSet on a persistent volume. The cluster needs a working default StorageClass (inspect with `kubectl get storageclass`); the stock Kind provisioner normally supplies one.

Deploy and forward shortcuts (if Make is available):

```bash
make k8s-images
make k8s-deploy
make k8s-forward
```

## Swagger / OpenAPI

Once the app is running (Compose or Kubernetes port-forward):

- Swagger UI: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)
- OpenAPI JSON: [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- OpenAPI YAML: [http://localhost:8080/v3/api-docs.yaml](http://localhost:8080/v3/api-docs.yaml)

Use Swagger's **Try it out** to create or inspect a link. For redirect testing, use `curl -i` to inspect the 302 and Location header without following the destination. Swagger's browser may follow the external redirect instead. Swagger is enabled for local development; set `SWAGGER_ENABLED=false` on the API to disable docs and UI before a public deployment.

## API contract

| Method | Endpoint | Behavior |
|---|---|---|
| POST | /api/urls | 201, returns new code and relative shortPath |
| GET | /api/urls/{code} | 200 metadata, including expired flag; 404 missing |
| GET | /r/{code} | 302 active; 404 unknown; 410 expired |

```bash
curl -i -X POST http://localhost:8080/api/urls \
  -H 'Content-Type: application/json' \
  -d '{"longUrl":"https://example.com/design","customAlias":"my-link","expiresAt":null}'
curl -i http://localhost:8080/r/my-link
```

Example response:

```json
{
  "code": "my-link",
  "longUrl": "https://example.com/design",
  "shortPath": "/r/my-link",
  "createdAt": "2026-12-23T00:00:00Z",
  "expiresAt": null,
  "expired": false
}
```

The URL is constructed from the frontend's current origin and shortPath. A path prefix (/r/) avoids collisions with UI and API routes. Expiration is an optional ISO 8601 UTC timestamp. Alias conflicts return 409. Invalid URLs, aliases, or past expiration return 400. Only HTTP(S) destinations are accepted, without embedded credentials. The service does not fetch a destination server-side.

## Design

```mermaid
flowchart LR
  B[Browser] --> UI[Nginx + React SPA]
  UI -->|POST /api/urls| API[Spring Boot]
  UI -->|GET /r/code| API
  API -->|nextval and INSERT ON CONFLICT| PG[(PostgreSQL)]
  API -->|302 Location, no-store| UI
  UI --> B
```

Generated codes use a PostgreSQL sequence encoded in Base62; custom aliases share the same namespace. INSERT ... ON CONFLICT DO NOTHING makes the primary key the uniqueness authority. Generated-code conflicts retry up to 10 times; custom aliases return 409 immediately. The redirect does a primary-key lookup and exact expiry evaluation. 302 plus Cache-Control: no-store avoids accidental stale browser redirects. Expired records are retained for 410 semantics.

See [architecture notes](docs/architecture.md) for trade-offs and scaling phases.

## Tests

- `bash tests/domain-check.sh` — dependency-free Java 21 checks (a JDK is required).
- `cd backend && mvn test` — JUnit rule and service tests (Maven + JDK).
- `python3 tests/smoke.py` — live HTTP, concurrency and expiry checks.
- CI workflow builds containers and performs smoke checks on push. View Actions in GitHub for run results.

## Local development only

The documented credentials are disposable local demo values, not secrets. The Compose UI binds to localhost; the cluster uses a port-forward. This demo intentionally has no authentication, rate limiting, abuse controls, quotas, or production TLS. Do not publicly expose an anonymous URL creation endpoint: add abuse prevention, rate limiting, and operational safeguards first. A single database is not highly available. Do not claim production scale based on running a local cluster.

## Roadmap

1. V1: create, redirect, custom aliases, expiry, Docker and Kind (Docker build and integration smoke tests passed on original V1; Kubernetes validation pending).
2. V2: Redis cache-aside, expiry-aware TTL, DB fallback, and load-test comparison.
3. V3: Kafka click events, consumer idempotency, analytics UI.
4. V4: distributed rate limiting, monitoring, load and failure experiments.
