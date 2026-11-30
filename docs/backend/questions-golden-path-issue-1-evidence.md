# Questions golden path issue #1 evidence

This is the pre-refactor characterization baseline for `services/questions`. Run it from that directory with `bash ./gradlew check` (the checked-in wrapper is not executable in this checkout). The characterization suite passed against the original production implementation on 2026-11-29: **31 tests passed**. `git diff --check` also passed.

## Boundary coverage

| Boundary | Characterization evidence |
| --- | --- |
| Public list | `QuestionsApplicationTests`: active session, validation order, filtering, diacritic-insensitive search, pagination, default page/page size/sort, string IDs, public answer redaction, image path mapping, and withdrawn records excluded. |
| Public detail | `QuestionsApplicationTests`: active session, validation order, string ID lookup, image URL mapping, public answer redaction, and withdrawn record returns 404. |
| Public practice | `QuestionsApplicationTests`: Core session/cookie checks, role denial, validation precedence, current correction only after Core allows it, blocked and Core outage error envelopes, revision reread, invalidation of a choice removed by a revision, and the two-attempt conflict envelope. |
| Private snapshot batch | `QuestionsApplicationTests`: service-token authentication, content hash and image mapping, repeatable snapshot, requested ordering, duplicate rejection, missing and withdrawn IDs fail the whole batch, and private route stays outside the public API. |
| Health | `HealthControllerTests`: status/version on success and 503 when the health port reports unavailable. The concrete JDBC probe's connection-failure path is not directly exercised by this suite. |
| Origin filter | `OriginFilterTests`: absent/allowed/disallowed origins, CORS headers, preflight handling, public write origin enforcement, and private route exemption. |
| Core HTTP adapter | The Spring integration suite uses a local `HttpServer` stub to exercise valid, expired, unauthorized-role and unavailable Core responses; it verifies cookie/service credential effects through the stub's response decisions. Practice tests exercise block decisions and revision changes during the call. |
| Questions-owned database | `QuestionsApplicationTests` use PostgreSQL Testcontainers and `question-catalog-v1.sql` for availability filtering, list/detail/practice/snapshot reads, owned schema/role privileges, and repeatable migrations. |

Focused additions for this issue are the public pagination/sort defaults, standard error envelopes for validation/session/not-found/conflict/dependency errors, private batch request ordering, absent-ID all-or-error behavior, and practice choice revalidation after a revision removes that choice in `QuestionsApplicationTests`. No production code changed for this baseline. The observed behavior in these cases agrees with the normative contract; no discrepancy was found.

## Checks and infrastructure

- `bash ./gradlew check` — **passed**, including Spotless, detekt, compilation, all 31 tests, and the `check` lifecycle task.
- The integration suite started PostgreSQL through Testcontainers and used the in-process Core HTTP stub. Docker/Testcontainers was available for this run. These checks are infrastructure-dependent; when Docker is unavailable, the integration class cannot establish its database and HTTP-boundary evidence.
- The `B16_OPENAPI_COVERAGE=true` success-response sweep is opt-in and was not run as part of `check`; the suite's missing-session route probes did run.
- `git diff --check` — **passed**.
