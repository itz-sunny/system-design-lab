# Architecture and trade-offs

For last-minute interview prep, see the [revision sheet and scaled architecture](interview-revision.md). The diagrams in this document describe the current V1 implementation.

## Requirements
- Create independent mappings from a long URL to a unique short code; optional case-sensitive alias and expiration.
- Redirect without server-side fetching, return 404 if unknown or 410 if expired.
- Enable runnable local infrastructure and repeatable correctness checks.
- Target a read-heavy workload as a qualitative design goal. No measured throughput or production SLO claim yet.

## Deployed V1 topology

```mermaid
flowchart LR
    B[Browser] --> F[Nginx and React UI]
    F -->|API and Swagger proxy| S[API Kubernetes Service]
    S --> A1[API pod 1]
    S --> A2[API pod 2]
    A1 --> PG[(PostgreSQL StatefulSet)]
    A2 --> PG
    PG --> PVC[(Persistent volume)]
```

Docker Compose runs one API instance. Kind manifests specify two; Kubernetes runtime has not yet been verified.

## Sequence

```mermaid
sequenceDiagram
    participant U as UI
    participant A as API
    participant D as PostgreSQL
    U->>A: POST /api/urls
    A->>A: Validate request
    alt Generated code
      A->>D: SELECT nextval
      A->>A: Base62 encode
    end
    A->>D: INSERT ON CONFLICT DO NOTHING RETURNING
    alt Inserted
      D-->>A: Mapping
      A-->>U: 201 + shortPath
    else Custom alias exists
      A-->>U: 409
    else Generated code conflict
      A->>A: Bounded retry
    end
```

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as API
    participant D as PostgreSQL
    B->>A: GET /r/code
    A->>D: SELECT WHERE short_code = code
    alt Unknown
      A-->>B: 404
    else Expired
      A-->>B: 410
    else Active
      A-->>B: 302 Location + no-store
    end
```

## Data model
`urls(short_code PK, long_url, created_at, expires_at)`. The primary key supplies a case-sensitive B-tree lookup and concurrency guarantee. The expiry index is reserved for future cleanup work. Records are kept after expiry to distinguish expired vs missing. Multiple codes may represent the same URL. There is no owner table or global listing.

## Correctness and trade-offs
- PostgreSQL owns the sequence and data. Sequence values can skip due to failures; consecutive IDs aren't a requirement.
- Sequential Base62 codes are predictable. They must not be treated as authentication or private identifiers. A production service can use random IDs, obscured IDs, or access control.
- Custom aliases can collide with a generated code; database conflict handling is authoritative.
- No cache means direct indexed reads and consistent post-create lookups, but the primary DB is a scaling bottleneck.
- Two API pods illustrate horizontal scaling; one UI pod and one DB mean the deployment is not highly available.
- The UI holds browser-local history, which is not a durable analytics store. The API uses explicit expiry; local UI expiry status is advisory until checked against the API.

## Benchmark plan (not yet executed)
- Measure p50/p95/p99 redirect latency and throughput with one and two API replicas.
- Repeat after cache-aside, under identical generated traffic, report cache hit rate and database QPS.
- Kill an API pod while traffic is active; measure failures/recovery, inspect readiness and connection pool behavior.
- Test database outage and restoration. Kubernetes recreation is not database replication.
- Record hardware, request mix, concurrency, test length, samples, and independently measured outputs.

## Future design
- Redis: store mapping plus absolute expiry, TTL no longer than remaining expiry. Database remains source of truth.
- Kafka: emit click events asynchronously and track consumer duplicate handling. 302 remains independent from analytics delivery; decide how much analytics loss is acceptable.
- Rate limiting and abuse safeguards before any public deployment.
