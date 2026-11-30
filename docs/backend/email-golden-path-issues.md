# Email golden path refactoring issues

Execute #1 through #5 in order, locally, within `services/email`. Follow the [Core golden path guide](core-golden-path-guide.md) and repository review and commit instructions. Preserve the [architecture](../../ARCHITECTURE.md), [operation ownership](operation-ownership.md), [public HTTP contract](../http/openapi.json) and [outbox operations protocol](outbox-operations.md). Core publishes encrypted events. Email consumes them, owns its delivery records and exposes internal operations and health endpoints. Preserve that division throughout.

Use small Python scripts for repetitive changes such as moving Kotlin files and updating package declarations and imports. Limit each script to the current issue, review its diff and run that issue’s checks.

For #2–#4, write each ArchUnit rule before changing the production boundary it governs. Run it against the original classes and record the specific violation. For an already compliant boundary, demonstrate detection with a violating test fixture. After each slice, rerun all accumulated rules and the #1 baseline. Record commands, results and skips. A skipped infrastructure test leaves its behavior unverified.

## #1 · Establish the Email behavioral baseline

Run the existing Email Gradle checks against unchanged production code. Map the following contracts to named tests. Reuse EmailApplicationTests, HttpEmailSenderTests and HealthControllerTests and add focused characterization cases for uncovered behavior.

- Exercise all three version-1 event types: confirmation, password reset and announcement. Pin envelope validation, key ID and authenticated decryption, payload requirements, poison recording when an ID is recoverable, and rejection to the dead-letter queue (DLQ). A malformed duplicate must preserve a successful delivery.
- Pin the event ID as the deduplication key, the five-attempt limit, retry publication before acknowledgment, unknown status after ambiguous or interrupted sends, and terminal duplicate handling. Exercise the real PostgreSQL and RabbitMQ paths with the existing Testcontainers setup.
- Pin operator redrive authentication before ID validation, response statuses, claim eligibility and recovery after confirmed republish. Preserve health status and dependency reporting, Email schema privileges, provider payloads, stable provider keys, action links and HTML escaping. Use synthetic credentials and the existing test mail senders.
- Establish a passing baseline before #2. If observed behavior conflicts with a documented contract, record the discrepancy for resolution before changing the affected path.

## #2 · Move delivery and health into Core’s feature layout

Depends on #1.

- First add ArchUnit placement rules for the existing HTTP controllers and Rabbit listener, using Core’s test setup. Check annotated entry points so a rule still selects them after a move.
- Organize delivery and health into feature-owned inbound adapters, application, output adapters and configuration. Separate the redrive HTTP controller from messaging, move IdentityEventTopology into configuration and split co-located declarations following Core’s Kotlin conventions.
- Keep this slice mechanical. Preserve configuration keys, Spring bean discovery, exchange and queue names, bindings, retry TTL, manual acknowledgment mode, SQL, migrations and provider configuration. Update existing architecture checks for the new locations and verify context startup and broker topology.

## #3 · Put event processing behind application input ports

Depends on #2.

- First write an ArchUnit rule that catches the Rabbit listener’s direct dependencies on the concrete delivery processor and delivery store. Route valid events and poison recording through application input ports. Keep envelope decoding and broker acknowledgment in the inbound adapter. Keep JDBC and provider HTTP calls in outbound adapters.
- Reuse the delivery workflow shared by identity and announcement emails. Test it directly without Spring. Assert the order of the store claim, provider call and status update, and verify the returned outcome for success, retryable failure, exhausted retries, ambiguous failure and duplicate delivery. Preserve existing transaction boundaries around remote calls.
- Run shared delivery-store contract assertions against a test substitute and the PostgreSQL adapter. Verify attempt counting, duplicate suppression, interrupted sends and poison handling. Verify broker-specific behavior separately with RabbitMQ, including republishing the original encrypted body and receiving publisher confirmation before acknowledging a retry.

## #4 · Complete redrive and health boundaries and review delivery semantics

Depends on #3.

- Before editing production code, add ArchUnit rules catching controller dependencies on concrete redrive and health use cases. Enforce framework- and adapter-free application and domain code. Route both controllers through input ports. Preserve operator-token handling, empty response bodies and the existing 401, 404 and 202 mappings.
- Test redrive directly with port substitutes. Verify claim before republish, finish after success, release on a missing message or exception, and no republish for in-progress or ineligible claims. Exercise claim exclusivity with PostgreSQL and the confirm-before-ack recovery path with RabbitMQ. Preserve DLQ message properties and handling of unrelated messages.
- Have the independent reviewer trace valid and poison events, retry, redrive and health from each entry point through its use case to the output ports. Record the owning code and test for each decision. Verify that delivery policy owns resend decisions, while Rabbit adapters own publisher confirms and acknowledgments. Apply the repository’s database-review requirement to transaction, query or concurrency changes. Rerun the full behavioral baseline.

## #5 · Verify ktlint, detekt and Konsist through the Email build

Depends on #4.

- Reuse Email’s existing Spotless ktlint and detekt configuration. Compare it with the [Core build](../../services/core/build.gradle), retain the inbound-package naming allowance and resolve findings in the migrated Email code.
- Add Konsist using Core’s test dependency version. Adapt the [Core source conventions](../../services/core/src/test/kotlin/br/com/ajadigital/core/CoreKonsistTests.kt) for constructor injection, domain dependencies and HTTP return types. Respect the redrive controller’s empty-body contract. Demonstrate detection of a representative violation for each new rule. Keep the ArchUnit tests enabled.
- From `services/email`, run `./gradlew spotlessCheck detekt`, the Email Konsist test class by name, and `./gradlew check`. Verify that normal Gradle verification executes all three tools. Record actual integration-test execution and remaining gaps alongside the final results.
