# Questions golden path refactoring issues

Execute issues #1 through #5 in order. They follow the [Core golden path guide](core-golden-path-guide.md). Each issue must preserve the contracts in [ARCHITECTURE.md](../../ARCHITECTURE.md), [operation ownership](operation-ownership.md), and the [normative OpenAPI specification](../http/openapi.json).

Use small Python scripts for repetitive, mechanical changes such as moving Kotlin files and updating their package declarations and imports. Scope each script to the files covered by the current issue, review the resulting diff, and run that issue’s checks before committing.

For issues #2–#4, write the ArchUnit rule for each boundary before editing the production code it covers. Run it on the pre-change classes and record the command and the offending class, dependency or method call. If production already satisfies the rule, prove it rejects a deliberately violating test fixture. After the change, run the rule against production again and rerun the #1 characterization suite. Keep passing rules enabled in subsequent issues.

## #1 · Characterize Questions contracts before refactoring

Evidence: [issue #1 characterization baseline](questions-golden-path-issue-1-evidence.md).

Inventory the three public question operations, private snapshot batch, health probes, origin filter, Core HTTP calls and Questions-owned database access. Map existing tests to those boundaries and add focused characterization cases for uncovered observable behavior.

- Pin cookie and origin handling, error precedence and envelopes, pagination/sort defaults, string IDs, image URLs, and answer visibility.
- Pin snapshot authentication, batch ordering, duplicate/missing IDs and all-or-error behavior. Cover practice when a revision changes and when Core is unavailable.
- Run the characterization suite against the original implementation before any production edit. Start #2 only after the suite passes. If observed behavior contradicts a normative contract, record the discrepancy for resolution before refactoring that behavior.
- Record the Questions Gradle check result and any infrastructure-dependent checks separately. Deliver evidence that later slices can rerun.

## #2 · Align Questions packages and wiring with Core

Depends on #1.

Evidence: [issue #2 architecture and characterization evidence](questions-golden-path-issue-2-evidence.md).

Apply the feature-first layout from the Core golden path guide to the catalog and health code. Split co-located controllers, HTTP DTOs, handlers, models and failures into matching Kotlin files. Place ports, adapters and Spring wiring with their owning feature. Keep the application entry point discoverable.

- First add a Questions ArchUnit test using Core’s test setup as the reference. Select the catalog and health controllers by their Spring annotation and require them to reside in their feature’s inbound controller package. Verify that the rule reports the existing root-package controllers before moving them.
- Preserve route discovery, handler scope, origin filtering and readiness behavior.
- Keep this move mechanical. Preserve existing SQL, Core HTTP calls and application logic.
- Update architecture tests and imports for the new locations. Run the characterization suite and a Spring context test.

## #3 · Route Questions catalog reads and private snapshots through input ports

Depends on #2.

Replace the list, get and batch-snapshot paths through `ReadQuestionCatalog` with named application input ports and use cases. Controllers map HTTP inputs and outputs. Application code owns validation and operation order. Reuse the catalog and session boundaries and keep JDBC and remote calls in adapters.

- First add an ArchUnit call rule scoped to the list, get and snapshot handlers. Verify that it detects their current direct calls to the concrete catalog reader, then enforce calls through the catalog input ports. Leave the practice handler for #4.
- Test the input ports without Spring. Preserve session checks before query validation on public reads and authentication at the private snapshot boundary.
- Preserve available-question filtering, pagination, image URL mapping and public answer redaction. Return snapshots in request order with unchanged batch limits and failure semantics.
- Run shared catalog output-port contract assertions against both the use-case test substitute and the JDBC adapter backed by PostgreSQL. Use equivalent data to verify availability filtering, ordering and pagination across a page boundary. Reuse existing coverage and record a passing result for each implementation.
- Exercise the existing Core-facing snapshot contract and Questions HTTP tests. Keep the existing SQL and schema.

## #4 · Extract Questions practice workflow and enforce service boundaries

Depends on #3.

Move the practice workflow from `QuestionController` into a `PracticeQuestionInputPort` and use case. Keep Jackson and HTTP error mapping in the inbound adapter. Keep Core session/block introspection and catalog access behind output ports.

- First add an ArchUnit dependency rule covering controller access to concrete use cases and output ports. Verify that it catches the practice controller’s direct session-introspection dependency. Cover health controllers as part of the same rule. Add the application/domain rule excluding framework and adapter dependencies before editing those layers.
- Use port substitutes to verify the existing order of the session check, question lookup, validation, block check and catalog reread. On revision change revalidate the choice and preserve the two-attempt bound. Check stable blocked, changed-twice, successful and dependency-failure outcomes.
- Preserve response fields and both conflict envelopes. Return answer details only after a successful decision.
- Bring health wiring behind an input port where needed. Run all accumulated ArchUnit rules, the Questions Gradle check and the contract tests from the baseline.
- Have the independent reviewer trace list, get, snapshots and practice from HTTP through the input port and use case to the output ports. Record the owning use case and supporting test for each operation. For practice, verify through a direct input-port test without Spring that the use case owns the block check, catalog reread, choice revalidation and retry decision.

## #5 · Enforce Questions conventions with ktlint, detekt and Konsist

Depends on #4.

Evidence: [issue #5 verification evidence](questions-golden-path-issue-5-evidence.md).

Use the [Core Gradle build](../../services/core/build.gradle) and [Core Konsist tests](../../services/core/src/test/kotlin/br/com/ajadigital/core/CoreKonsistTests.kt) as references for the Questions verification build.

- Reuse the existing Spotless ktlint and detekt configuration in Questions. Check their rules against Core for the migrated layout, including the Kotlin package-name setting for inbound adapters. Resolve findings in Questions and document any necessary rule exception.
- Add Konsist to the Questions test suite using Core’s version. Port applicable source conventions, including constructor injection and controller return types. For each new rule, demonstrate that a representative violation fails before recording a passing production run. Keep the ArchUnit dependency tests enabled.
- From `services/questions`, run `./gradlew spotlessCheck detekt`, run the Questions Konsist test class by name, and run `./gradlew check`. Verify the normal `check` task includes formatting, static analysis and the Konsist tests. Record commands, outcomes and any skipped checks.
