# Email golden-path verification

## Issue #1: behavioral baseline

Baseline and post-characterization verification ran from `services/email` on `codex/email-golden-path`.

| Command | Result |
| --- | --- |
| `./gradlew check` | Could not start: wrapper is not executable (`Permission denied`, exit 126). |
| `bash gradlew check` (unchanged production and tests) | Passed. A first overlapping run failed during Gradle result aggregation because concurrent checks shared `build/test-results/test/binary/in-progress-results-generic.bin`; rerun after the other Email checks ended passed. |
| `bash gradlew test --tests br.com.ajadigital.email.EmailApplicationTests` | Passed after characterization additions. |
| `bash gradlew test --tests br.com.ajadigital.email.IdentityEventConsumerTests --tests br.com.ajadigital.email.EmailApplicationTests` | Passed after deterministic broker-order and DLQ assertions were added. |
| `bash gradlew check` (final) | Passed: 26 tests, 0 failures, 0 skipped. PostgreSQL and RabbitMQ Testcontainers tests executed. |

Gradle's `checkKotlinGradlePluginConfigurationErrors` task reports `SKIPPED`; this is not a skipped test. No integration test was skipped. Existing compiler/deprecation warnings remain.

### Contract-to-test map

| Contract | Named test evidence |
| --- | --- |
| Confirmation, password-reset and announcement v1 delivery; event-ID deduplication and terminal duplicates | `confirmed event is sent once and duplicate is acknowledged`; `ambiguous provider outcome is terminal and duplicate does not resend`; `announcement email uses its template and records ambiguous provider state` |
| Envelope/key-ID/version validation, authenticated decryption and required payload; poison recording for recoverable IDs and exact message DLQ rejection | `invalid encrypted event is recorded as poison and moved to dlq`; `invalid key id authentication tag and payload are recorded as poison` |
| Successful delivery is preserved when a malformed duplicate reuses its ID | `malformed duplicate cannot downgrade sent delivery` |
| Retry path, publisher confirmation before acknowledgment, and five-attempt limit | `temporary provider failure retries and then acknowledges`; `fifth failed provider attempt is terminal`; `retry is publisher confirmed before the original delivery is acknowledged`; `failed retry confirmation leaves the original delivery unacknowledged` |
| Ambiguous/interrupted provider outcome becomes unknown and is not resent | `ambiguous provider outcome is terminal and duplicate does not resend`; `consumer restart recovery treats persisted sending state as ambiguous` |
| Operator authentication precedes ID validation; status/body mapping and eligibility | `email operator rejects blank configured secret`; `operator authenticates before id validation and cannot redrive a sent event`; `operator can redrive a dead encrypted event after provider recovery` |
| Confirmed redrive recovery, DLQ properties and unrelated-message preservation | `confirmed redrive before ack can be retried without duplicate send`; `redelivered dead event returns to dlq and can then be redriven` |
| Owned-schema privileges | `serviceUsesOwnedSchemaAndRole`; `migrationsAreRepeatable` |
| Health status, version and dependency availability | `healthReportsDependencyStateAndVersion` |
| Provider payloads, stable keys, action links, HTML escaping and announcement content | `resendModeUsesProviderPayloadAndFrontendActionLinks`; `mailpitModeUsesItsSendApiShape`; `announcementTemplateSendsTitleBodyAndStableProviderKey`; `announcementIncludesItsEncodedFrontendFragment`; `announcementHtmlEscapesUserContentAndKeepsPlainTextFallback` |

### Verification limit

`IdentityEventConsumerTests` deterministically records that publisher confirmation precedes acknowledgment and that failed confirmation leaves the original delivery unacknowledged. `temporary provider failure retries and then acknowledges` separately exercises the real RabbitMQ retry queue and observes the later successful attempt. Issue #3 still requires broker-specific confirmation and recovery checks against RabbitMQ itself.

## Issue #2: feature-owned placement

### Placement rules before moves

Added ArchUnit rules selecting classes annotated `@RestController` and methods annotated `@RabbitListener`; the rules require feature-owned controller and worker packages. Before changing production packages, ran:

| Command | Result |
| --- | --- |
| `bash gradlew test --tests br.com.ajadigital.email.ArchitectureTests` | Expected failure against original production packages: `HealthController` and `EmailDeliveryOperationsController` were outside `..adapters.in.controllers..`; `IdentityEventConsumer.consume` was outside `..adapters.in.workers..`. The compliant controller and worker fixtures passed both rules. |

### Placement changes and verification

Moved delivery and health code to feature-owned `adapters`, `application`, `domain`, and `configuration` packages. Split `IdentityEventTopology` from the worker, moved bean wiring out of `EmailApplication`, and separated the delivery request values and dead-letter output port into their own files. Configuration values, queue/exchange names, bindings, retry TTL, manual acknowledgment, SQL, migrations, HTTP routes, and provider behavior were kept intact.

| Command | Result |
| --- | --- |
| `bash gradlew test --tests br.com.ajadigital.email.ArchitectureTests --tests br.com.ajadigital.email.HealthControllerTests --tests br.com.ajadigital.email.IdentityEventConsumerTests` | Passed after moves; placement rules, fixture checks, health behavior, and listener behavior passed. |
| `bash gradlew spotlessApply` | Passed; applied Kotlin import ordering and whitespace formatting. |
| `bash gradlew check` | First attempt exposed that the annotated compliant worker fixture was also a Spring component and got registered against a nonexistent queue. Removed the component stereotype; the fixture remains available to ArchUnit without entering application scanning. |
| `bash gradlew check` (rerun) | Passed: 29 tests, 0 failures, 0 errors, 0 skipped. Includes 16 `EmailApplicationTests` using the existing PostgreSQL and RabbitMQ Testcontainers paths, 2 listener tests, 6 sender tests, 4 architecture tests, and 1 health test. |

`checkKotlinGradlePluginConfigurationErrors` is reported `SKIPPED` by Gradle; no test was skipped. Existing Jackson deprecation and nullable-result compiler warnings remain. No integration behavior was left unverified for this placement slice.

## Issue #3: delivery input ports and shared workflow

### Boundary rule before implementation

Added ArchUnit rules forbidding worker adapters from depending on the delivery use case implementation or `EmailDeliveryStore`. Before production changes, ran:

| Command | Result |
| --- | --- |
| `bash gradlew test --tests br.com.ajadigital.email.ArchitectureTests --no-daemon` | Expected failure: `IdentityEventConsumer` constructor/field and its two workflow calls depended on `ProcessIdentityEmail`; its constructor/field and poison-recording call depended on `EmailDeliveryStore`. The other four architecture tests passed. |

### Boundary and behavior changes

Added `ProcessEmailInputPort` for valid identity/announcement processing and poison recording. `ProcessEmailUseCase` implements the port and keeps both email types on the same delivery workflow. The worker retains envelope decoding, RabbitMQ publishing, confirms, and acknowledgments; it invokes only the input port. Added direct, Spring-free workflow tests for claim/provider/status ordering and success, retry, exhausted, ambiguous, and duplicate outcomes.

Added `EmailDeliveryStoreContract` and ran it against both an in-memory substitute and the PostgreSQL-backed `JdbcEmailDeliveryStore`. The contract covers incremented attempts, sent duplicate suppression, interrupted sends becoming terminal unknown state, poison recording, and preservation of a successful record when poison reuses its ID. A RabbitMQ Testcontainers test manually exercises retry handling and wraps the real publisher channel: it records confirmation only after the delegated `waitForConfirmsOrDie` returns successfully, then asserts that this event precedes original acknowledgment. At the original-ack boundary, it reads the retry with manual acknowledgment, verifies byte-for-byte equality with the original encrypted envelope, and acknowledges the consumed retry. The deterministic channel test separately verifies no original ack on failed confirmation.

No SQL, transaction, or concurrency behavior changed. `begin` still commits its claim before the provider call, and status updates remain separate after the remote call.

### Verification

| Command | Result |
| --- | --- |
| `bash gradlew test --tests br.com.ajadigital.email.ArchitectureTests --tests br.com.ajadigital.email.ProcessEmailUseCaseTests --tests br.com.ajadigital.email.InMemoryEmailDeliveryStoreTests --tests br.com.ajadigital.email.IdentityEventConsumerTests --no-daemon` | Passed; accumulated architecture rules, direct workflow cases, substitute store contract, and deterministic broker ordering passed. |
| `bash gradlew test --tests br.com.ajadigital.email.EmailApplicationTests --no-daemon` | Passed: 18 tests, 0 failures, 0 skipped. PostgreSQL and RabbitMQ Testcontainers paths executed, including the shared store contract and original encrypted retry body check. |
| `bash gradlew spotlessApply --no-daemon` | Passed; applied import ordering to changed production Kotlin sources. |
| `bash gradlew check --no-daemon` | Passed: 38 tests, 0 failures, 0 errors, 0 skipped. This includes the full #1 baseline and accumulated architecture rules; PostgreSQL and RabbitMQ Testcontainers tests executed. |

Gradle reports `checkKotlinGradlePluginConfigurationErrors` as `SKIPPED`; no test was skipped. Detekt and Spotless passed. Existing Jackson deprecation warnings remain. No integration behavior was left unverified for this slice.
