# URL shortener — interview revision sheet

An original, condensed study guide based on [Hello Interview's Bitly system design breakdown](https://www.hellointerview.com/learn/system-design/problem-breakdowns/bitly), adapted to this project's implementation. Use the example numbers as interview assumptions, not measured results.

## 1. Requirements and scope

- **Functional:** generate a short link from a valid long URL; optionally accept a custom alias and expiry; redirect users quickly.
- **Non-functional:** target ~100M DAU, 1B stored links, sub-100ms redirects, 99.99% availability and a read-heavy workload; aliases must be unique.
- **Out of scope initially:** user accounts, editing links, analytics, domain ownership and abuse detection. Discuss production safeguards before opening anonymous creation to the internet.

## 2. Back-of-the-envelope

| Assumption | Result |
| --- | --- |
| 100M users × 5 redirects/day | 500M redirects/day ≈ 5.8K reads/s average |
| Conservative 100× peak stress scenario | ~580K reads/s (round to 600K) |
| Illustrative 1,000:1 read/write ratio | ~500K writes/day ≈ 5.8 writes/s average |
| 1B rows × ~500 bytes/row | ~500 GB raw, excluding indexes, replication and overhead |
| Base62 code space | 62⁵ ≈ 916M; 62⁶ ≈ 56.8B; 62⁷ ≈ 3.52T |

Clarify assumptions with the interviewer: if writes are 100K/day instead, the average is ~1.16/s and the ratio is 5,000:1. Peak multiplier is a stress assumption, not a traffic prediction.

## 3. API and data model

| Endpoint (V1) | Contract |
| --- | --- |
| `POST /api/urls` | `{longUrl, customAlias?, expiresAt?}` → 201 + code/shortPath; 400 invalid; 409 alias conflict |
| `GET /r/{code}` | 302 + Location and no-store; 404 unknown; 410 expired |
| `GET /api/urls/{code}` | 200 metadata with expired flag; 404 unknown |

`urls(short_code PK, long_url, created_at, expires_at)` — indexed point lookup, no join needed for redirect. In an interview, `GET /{code}` is another valid design; V1 uses `/r/` to avoid UI/API route conflicts.

## 4. Architecture — current V1 vs interview target

**Implemented V1** ([deployment and detailed sequences](architecture.md)): browser → Nginx/React → Spring Boot → PostgreSQL. Database sequence + Base62 generates codes; SQL primary key enforces uniqueness. Docker runs one API instance; Kind manifests specify two. No cache yet.

**Scaled interview design (proposed, not implemented):**

```mermaid
flowchart LR
  C[Clients] --> LB[Edge and load balancer]
  LB -->|Create| W[Write service]
  LB -->|Redirect| R[Read service replicas]
  W -->|Reserve ID batches| I[(Redis ID allocator)]
  W -->|Atomic insert| P[(PostgreSQL primary)]
  P -->|Replication| S[(Read replicas)]
  R -->|Cache lookup and fill| K[(Redis mapping cache)]
  R -->|Cache miss| S
  R -->|Replica miss or lag fallback| P
  W -->|Invalidate cached misses| K
  R -->|302 Location| C
```

Read and write services may initially be the same stateless application, then scale independently. Regional edges and replicas reduce latency; a standby and failover policy are needed for high availability. Keep the cache and ID allocator logically separate so cache churn cannot evict allocator state.

## 5. Deep dive: unique short codes

| Strategy | Trade-off |
| --- | --- |
| Random Base62 | Simple and opaque, but collisions need retry |
| Truncated hash | Deterministic; collisions and alias/expiry semantics require care |
| Sequential counter + Base62 | Compact and efficient; predictable codes, counter requires coordination |

- **V1:** PostgreSQL `nextval` → Base62 → `INSERT ... ON CONFLICT DO NOTHING RETURNING`. Never do a check-then-insert for alias uniqueness. Retry generated collisions with a bound; return 409 for an existing custom alias.
- **Scale alternative:** Redis `INCR` is atomic on a single primary; reduce network round trips with `INCRBY counter 1000`. If returned high-water mark is H, allocate IDs H−999 through H locally. Gaps after crashes are harmless.
- Redis failover can lose acknowledged increments with asynchronous replication, so retain the DB uniqueness constraint, retry collisions, and design a durable ID allocation/fencing mechanism if uniqueness across shards is required. Regional disjoint ID ranges are another option.
- Codes are identifiers, not secrets. Sequential IDs are enumerable; authorization or suitably random tokens are needed for private links.

## 6. Deep dive: fast redirects and expiry

```mermaid
sequenceDiagram
  participant C as Client
  participant R as Redirect service
  participant K as Redis cache
  participant D as Database
  C->>R: GET /r/code
  R->>K: GET code
  alt Cache miss
    R->>D: Indexed lookup
    D-->>R: Mapping or not found
    R->>K: Cache eligible result with bounded TTL
  else Cache hit
    K-->>R: Mapping plus absolute expiry
  end
  R->>R: Check expiry at request time
  alt Active
    R-->>C: 302 Location plus no-store
  else Missing
    R-->>C: 404
  else Expired
    R-->>C: 410
  end
```

- Cache-aside: PostgreSQL is authoritative. For a finite-lived link, set TTL to the smaller of the default cache TTL and time remaining; always check absolute expiry. Never return stale links past expiry.
- 302 permits controlled redirect caching, but `Cache-Control: no-store` explicitly prevents browser caching in V1. Permanent 301 can bypass the service on future visits, complicating expiry, updates and click counts.
- At 600K peak redirects/s, 99% cache hits leave ~6K DB reads/s; 95% leaves 30K. Measure hit rate and latency rather than assuming them.
- Handle stampedes with per-key request coalescing (single-flight), TTL jitter bounded by expiry, and local/edge caching of viral links. Short negative caching protects against missing-code traffic; invalidate misses after successful creation.
- In replica lag, fall back to the primary on a replica miss before negative caching. If Redis fails, use bounded DB fallback, circuit breaking and load shedding; return 503 when capacity cannot safely serve requests.

## 7. Deep dive: storage, availability and analytics

- Start with indexed SQL and a unique primary key. Add cache and read replicas for read scale; shard by hash of short code only when capacity justifies the operational cost. Custom aliases still require a single authoritative namespace.
- Rely on multi-AZ primary/standby, health-aware routing, backups, tested failover and replica-lag monitoring. A single PostgreSQL pod with a PVC is persistence, not high availability.
- For multi-region writes, allocate disjoint ID ranges or use a strongly consistent allocator. Concurrent claims to the same custom alias require globally authoritative coordination; eventual replication alone does not guarantee uniqueness.
- Optional improvement: emit click events asynchronously to Kafka, with idempotent consumers and aggregated counters. Keep redirects independent of analytics downtime; explicitly choose acceptable loss and delivery semantics.
- Before public deployment: per-IP/user quotas, rate limits, malicious-link checks, secure operation of admin endpoints, TLS and monitoring. A URL shortener intentionally redirects; the server should not fetch arbitrary destinations.

## 8. Rapid-fire revision

| Interview follow-up | Answer anchor |
| --- | --- |
| Why SQL rather than NoSQL? | Indexed key lookup, uniqueness and modest assumed write QPS; migrate when a measured bottleneck demands it. |
| What if two users choose the same alias? | Database primary key + atomic insert; one wins, the other gets 409. |
| What if a viral link overwhelms one shard? | L1/edge caching, replicated hot values, request coalescing; scale read path independently. |
| What if a link expires while cached? | Check absolute expiry; bound cache TTL; do not cache redirects beyond expiry. |
| What if the counter crashes? | Gaps are okay; reused IDs are not. Persist allocation state, enforce uniqueness and retry. |
| What would you measure? | p50/p95/p99 redirect latency, RPS, hit ratio, DB QPS, pool saturation, error/timeout rate, replica lag, recovery time. |

**Interview flow:** requirements → capacity math → API/model → basic correct design → optimize the read path → allocator correctness → failure cases. **Portfolio proof:** original V1 Docker CI passed; local Kubernetes and proposed scale components have not been validated.
