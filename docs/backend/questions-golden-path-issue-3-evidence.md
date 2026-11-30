# Questions golden path issue #3 evidence

## Architecture boundary

Added `ArchitectureTests.catalog read handlers call named input ports`, scoped to the `list` and `get` methods on `QuestionController` and `snapshots` on `InternalQuestionSnapshotController`. It requires each handler to call its named input port and rejects direct calls to `ReadQuestionCatalog`. The negative fixture calls both `ListQuestionsInputPort` and `ReadQuestionCatalog`; its assertion requires the failure report to contain the concrete reader call diagnostic, proving the direct-call prohibition independently of the missing-port check. The `practice` method is outside this rule and remains for issue #4.

Before production edits, ran from `services/questions`:

```sh
bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog read handlers call named input ports'
```

It failed as intended. ArchUnit reported these direct calls:

- `QuestionController.list(...)` → `ReadQuestionCatalog.list(QuestionFilters, Int, Int, String)`.
- `QuestionController.get(...)` → `ReadQuestionCatalog.get(String)`.
- `InternalQuestionSnapshotController.snapshots(...)` → `ReadQuestionCatalog.snapshots(List)`.

After the changes, the production rule and violating-fixture test both pass. The controller’s `practice` handler still calls `ReadQuestionCatalog.get` and is intentionally left for issue #4.

## Changes and behavior

Added `ListQuestionsInputPort`, `GetQuestionInputPort`, and `ReadQuestionSnapshotsInputPort`, implemented by `ListQuestions`, `GetQuestion`, and `ReadQuestionSnapshots`. Public list and detail use cases now own session validation, query/id validation, and ordering before the catalog read. The public controller maps raw HTTP values and maps results to the existing response models. The private controller keeps constant-time service-token authentication before calling the snapshot input port.

The snapshot use case keeps batch size 1–100, ID validation, duplicate rejection, all-or-error missing/withdrawn handling, and request ordering. Public response mapping still filters unavailable questions in the JDBC adapter, applies pagination and sorting, creates Core image URLs, and redacts answer fields. No SQL, schema, route, response, or external service behavior changed.

Added direct no-Spring input-port tests for session-before-validation ordering, list defaults, snapshot request ordering, duplicate rejection, and missing-question failure. A shared `QuestionCatalog` output-port contract assertion verifies available-row filtering, ID ordering, and pagination across a page boundary against an in-memory test substitute and the JDBC adapter running against PostgreSQL. Existing HTTP characterization includes the Core-facing snapshot authentication, ordering, and all-or-error cases.

## Verification

From `services/questions`:

- Pre-change ArchUnit command above — failed as intended and reported the three direct calls listed above.
- `bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog read handlers call named input ports' --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog read rule rejects direct reader call from list handler'` — passed after the change.
- `bash ./gradlew check` — passed, including detekt, Spotless, compilation, Spring integration tests, and the full characterization suite. Test XML reported **42 tests, 0 failures, 0 errors, 0 skipped**; this includes the JDBC output-port contract assertion and the direct input-port tests.
- Built the updated Questions process with `bash ./gradlew bootJar` from `services/questions`, then ran `bash ./gradlew test --tests 'br.com.ajadigital.core.assessment.AssessmentIntegrationTests.coreAuthorsAgainstTheRealAuthenticatedQuestionsSnapshotEndpoint'` from `services/core` — **passed**, 1 test, 0 failures/errors/skips. This exercises Core authoring against a fresh Questions boot jar through the authenticated private snapshot endpoint.
- After strengthening the negative fixture to call both the required input port and forbidden concrete reader, the focused production rule and fixture tests passed with `bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog read handlers call named input ports' --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog read rule rejects direct reader call from list handler'` from `services/questions`. The fixture assertion checks for the `ReadQuestionCatalog.get` direct-call diagnostic.
- Docker/Testcontainers and PostgreSQL were available; the private snapshot HTTP contract and PostgreSQL-backed adapter checks ran. No infrastructure-dependent checks were skipped.
- The database review approved the catalog adapter contract test. Its scope is the issue-required availability filtering, ID ordering, and pagination boundary; it does not claim coverage of every catalog filter or sort mode.
- `git diff --check` — passed.
