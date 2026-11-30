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

## Issue #4: redrive and health boundaries

### Boundary rules before implementation

Added ArchUnit rules requiring the redrive and health controllers to depend on input ports, and requiring application/domain classes to stay free of framework and adapter dependencies. The original production classes were checked before changing their constructor boundaries:

| Command | Result |
| --- | --- |
| `bash gradlew test --tests br.com.ajadigital.email.ArchitectureTests --no-daemon` | Expected failures identified direct controller dependencies on `RedriveDeadEmail` and `CheckServiceHealth`; the application/domain rule passed against the original classes. |

A fixture with a `JdbcTemplate` dependency demonstrates that the application/domain rule detects a framework dependency. The controllers now use `RedriveEmailInputPort` and `CheckServiceHealthInputPort`; operator authentication order, response statuses, and empty bodies are unchanged.

### Decision ownership and reviewer trace

| Entry point/decision | Owning code | Test evidence |
| --- | --- | --- |
| Valid event decoding and dispatch | `IdentityEventConsumer` decodes and validates the envelope, then calls `ProcessEmailInputPort`. | `IdentityEventConsumerTests`; `EmailApplicationTests` for valid event types and encrypted envelopes. |
| Delivery claim, send, terminal status, and resend/retry decision | `ProcessEmailUseCase` owns the shared workflow and decides whether the result is acknowledge, retry, or dead. `EmailDeliveryStore` and `EmailSender` are output ports. | `ProcessEmailUseCaseTests` checks store claim → provider → status order and success, retryable failure, exhausted retries, ambiguity, and duplicate delivery. `EmailApplicationTests` covers PostgreSQL/RabbitMQ delivery and the attempt limit. |
| Poison classification, recording, and DLQ rejection | `IdentityEventConsumer` owns decoding, recoverable-ID poison dispatch through `ProcessEmailInputPort`, and broker rejection. `ProcessEmailUseCase` delegates poison persistence through `EmailDeliveryStore`. | `IdentityEventConsumerTests`; `EmailApplicationTests` invalid envelope/key/tag/payload, poison persistence, and malformed duplicate cases. |
| Retry publication and acknowledgment | Delivery policy decides to retry. `IdentityEventConsumer` owns publishing the original encrypted body to the retry queue, waiting for RabbitMQ confirmation, then acknowledging the original message. | `IdentityEventConsumerTests` checks confirm-before-ack and no ack after failed confirmation. `EmailApplicationTests` verifies real broker retry body identity, confirm-before-ack order, and eventual processing. |
| Redrive eligibility, claim, finish, and release | `EmailDeliveryOperationsController` authenticates and maps IDs/statuses; `RedriveDeadEmail` owns claim/republish/finish/release decisions through `RedriveEmailInputPort`, `EmailDeliveryStore`, and `EmailDeadLetterQueue`. | `RedriveDeadEmailTests` covers claim before republish, finish on success, release for missing message/exception, and no republish for in-progress/ineligible claims. `EmailApplicationTests` covers operator auth/status mapping and post-redrive delivery. |
| Redrive publisher confirmation, message properties, and DLQ acknowledgment | `RabbitEmailDeadLetterQueue` scans for the event, preserves the original properties, publishes to the event queue, waits for confirmation, then acknowledges matching DLQ messages; unrelated messages are requeued. | `EmailApplicationTests`: `redelivered dead event returns to dlq and can then be redriven`; `confirmed redrive before ack can be retried without duplicate send`. These cover retained correlation/headers, unrelated poison preservation, and recovery after confirmation but before DLQ acknowledgment. |
| Health status and dependency reporting | `HealthController` maps `CheckServiceHealthInputPort` output; `CheckServiceHealth` queries the `HealthProbe` output port and returns `ServiceReadiness`. | `HealthControllerTests` covers available/unavailable status, version, and response. |

The independent code reviewer traced valid events, poison, retry, redrive, and health through their entry adapters, use cases, and output ports and approved the diff with no findings. Delivery policy owns resend decisions; RabbitMQ adapters own publisher confirms and acknowledgments.

The database reviewer approved the PostgreSQL claim-exclusivity coverage with no findings. The test synchronizes two `JdbcEmailDeliveryStore.claimRedrive` calls and asserts one `CLAIMED` and one `IN_PROGRESS`. SQL, migrations, and transaction boundaries were unchanged; broker work remains outside database transactions.

### Verification

| Command | Result |
| --- | --- |
| `bash gradlew test --tests br.com.ajadigital.email.ArchitectureTests --tests br.com.ajadigital.email.RedriveDeadEmailTests --no-daemon` | Passed: accumulated ArchUnit rules and direct redrive tests; the violating framework fixture was rejected as expected. |
| `bash gradlew test --no-daemon` | Passed: 47 tests, 0 failures, 0 errors, 0 skipped. PostgreSQL and RabbitMQ Testcontainers tests executed, including concurrent claim exclusivity and redrive recovery. |
| `bash gradlew check --no-daemon` | Passed: detekt, Spotless, and the test suite; 8 actionable tasks, 3 executed and 5 up-to-date. |
| `git diff --check` | Passed. |

The first pre-edit rule run had the two expected controller violations; the verification runs after the boundary changes passed. `checkKotlinGradlePluginConfigurationErrors` is Gradle-reported as `SKIPPED`, not a test. No test was skipped. The module's wrapper lacks its executable bit, so commands used `bash gradlew` from `services/email`.

## Issue #5: Email build conventions

Reused Email's existing Spotless ktlint and detekt configuration and retained the ktlint package-name allowance required for the escaped architectural package segment `in`. Added Konsist `0.17.3`, matching Core, and adapted its source conventions for constructor injection, domain dependencies, and controller response types. Each rule has a representative invalid fixture. The redrive controller remains `ResponseEntity<Void>` and builds empty 401/404/202 responses; no HTTP contract changed. Existing ArchUnit tests remain enabled.

### Verification

| Command | Result |
| --- | --- |
| `bash gradlew spotlessCheck detekt` | Passed. Spotless ktlint and detekt completed successfully. |
| `bash gradlew test --tests br.com.ajadigital.email.EmailKonsistTests` | Passed: the production conventions pass and the three violating fixtures are detected. |
| `bash gradlew check` | Passed in 52s: 50 tests across 9 XML suites, 0 failures, 0 errors, 0 skipped. |
| `git diff --check` | Passed. |

The normal `check` task graph included `:detekt`, `:spotlessCheck` (including `:spotlessKotlinCheck`), `:test` (including Konsist and ArchUnit), and `:check`. Detekt and Spotless were reported `UP-TO-DATE` in this run; both were also invoked directly by the command above. Gradle reports `checkKotlinGradlePluginConfigurationErrors` as `SKIPPED`; this is not a test. The pre-existing `detektTest` task remains disabled, and Spotless/detekt source sets target production Kotlin, matching the existing Email/Core setup.

`EmailApplicationTests` ran 19 tests with 0 skipped. The suite uses its PostgreSQL and RabbitMQ Testcontainers, so the full check exercised the infrastructure-backed delivery, retry, poison, and redrive paths. No integration test or infrastructure behavior was skipped in this run.

The first full check exposed a fixture placement issue: `ArchitectureTests` imports all `architecturefixtures` and requires each `@RestController` fixture to reside under `..adapters.in.controllers..`. The new invalid-response fixture initially violated that placement rule. It was moved to `architecturefixtures.adapters.in.controllers.konsist`, preserving its deliberately internal return type while satisfying ArchUnit's positive placement rule. The subsequent full check and named Konsist run passed. The module wrapper is not executable, so the recorded commands use `bash gradlew` from `services/email`.
