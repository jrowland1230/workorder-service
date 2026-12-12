# PostgreSQL Query Plan Analysis

This note explains two `EXPLAIN (ANALYZE, BUFFERS)` plans for work-order search against the local PostgreSQL database. At capture time, the database had 6,010 work orders, 6,020 technicians, and 6,021 assignments. The JMeter-created work orders use titles containing `pump` and are in `COMPLETED` status, so the broad search below matches nearly all of those work orders.

Both plans are read-only `SELECT` statements. `ANALYZE` executes the query to report actual timings and row counts.

## Plan 1: Search for one technician

This plan filters by a specific technician UUID, completed status, and the text `pump`. The plan the user first supplied returned one row in 0.240 ms. A fresh execution against the current database had the same plan shape and returned one row in 0.110 ms.

Plan shape:

```text
Index Scan on work_order_assignments using idx_work_order_assignments_technician_id
  -> Index Scan on work_orders using work_orders_pkey
       -> Filter status and title/description text
  -> Sort and Unique
```

PostgreSQL first uses the technician index to find that person's assignment, then uses the work-order primary key to fetch the order. It checks status and text on that single candidate. The `Sort` and `Unique` implement the requested ordering and `DISTINCT`; at one result, they are negligible. All buffers were cache hits. This is an efficient, highly selective lookup.

## Plan 2: Broad search without technician filter

This plan filters completed work orders by the text `pump`, without a technician UUID. It returned 6,000 rows in 6.860 ms.

Plan shape:

```text
Sequential Scan on work_orders (6,000 rows matched; 10 filtered out)
  -> Hash Right Join with work_order_assignments (6,021 rows scanned)
  -> Sort by created_at DESC
  -> Unique
```

PostgreSQL reads the small tables sequentially, hashes the matching work orders for the assignment join, then sorts and deduplicates the results. This is reasonable at the current table size and returned results quickly. The sort used about 896 kB of memory and did not spill to disk; all 209 shared buffers were cache hits. The `status` and assignment indexes were not chosen because this broad filter returns most of the work orders, making table scans cheaper.

The planner estimated 96 matching rows but actually returned 6,000. PostgreSQL had analyzed both tables, so the mismatch likely comes from estimating the contains-text predicate (`LIKE '%pump%'`), which matches nearly every JMeter-created title. This can affect plan choices for other data distributions. The regular B-tree indexes do not accelerate a leading-wildcard contains search. A trigram index could help when that predicate is selective on a larger dataset, but will not make a search faster if it still returns nearly every row.

## Takeaways

- Technician-filtered search is well supported by the technician assignment index and work-order primary key.
- The broad search currently completes quickly, and sequential scans are a sensible plan for these table sizes and match rate.
- Search results are not paginated. Returning thousands of orders can become costly in entity hydration, response serialization, and network transfer even when the database query itself is fast. Add pagination before data volume grows substantially.
- Recheck the broad plan with representative text that matches only a small subset, and after data distribution changes. Compare estimated and actual rows as well as execution time.
- These are local, single-execution measurements; they do not represent production concurrency or a production database.

## How database connections are managed

Spring Boot configures the application's `DataSource` from `spring.datasource.*` in `src/main/resources/application.properties`. The JDBC URL and credentials can be overridden with `DB_URL`, `DB_USER`, and `DB_PASSWORD`. In Compose, the API connects to `db:5432`; host tools connect through `localhost:5433`.

The Spring Data JPA starter provides Boot's pooled `DataSource` configuration (HikariCP when present on the runtime classpath). This project does not set custom pool sizes or timeouts, so it uses the framework defaults. HTTP requests do not each open a permanent database connection: service transactions borrow a pooled connection when database work is needed and release it back to the pool when the transaction ends. Write transactions include both the work-order mutation and its audit event; read methods use read-only transactions. `spring.jpa.open-in-view=false` prevents the persistence context from remaining open through response rendering.

This means query time is only one part of database-related request time. Under concurrent load, requests can also wait for an available pooled connection. No custom pool tuning is configured here; measure active, idle, and pending connections under representative load before changing pool limits.

## Reproduce

From the repository root, connect to the Compose database with `docker compose exec -T db psql -U app -d appdb` and run the same representative search queries with `EXPLAIN (ANALYZE, BUFFERS)`. Replace the technician UUID with one assigned to a completed order. The currently configured JMeter search endpoint uses completed status and a technician filter; the second plan removes that technician filter to show the broader scan behavior.
