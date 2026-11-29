# Questions golden path issue #4 evidence

## Pre-change architecture rules

Added production dependency rules for every `@RestController`: controllers may depend on incoming ports, but not concrete application use cases or outgoing ports. Added a rule for all application and domain classes that rejects framework, JDBC, and adapter dependencies. Health controllers are selected by the same controller rule.

Before editing production classes, ran from `services/questions`:

```sh
bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.controllers depend on input ports instead of use cases and output ports' --tests 'br.com.ajadigital.questions.ArchitectureTests.application and domain exclude frameworks and adapters' --tests 'br.com.ajadigital.questions.ArchitectureTests.controller dependency rule rejects practice dependencies' --tests 'br.com.ajadigital.questions.ArchitectureTests.application and domain dependency rule rejects framework and adapter imports'
```

The run failed on the production controller rule as intended and reported direct dependencies from `QuestionController` to `CoreSessionIntrospection`, `ReadQuestionCatalog`, `InvalidQuestionRequest`, and `QuestionCatalogChanged`, and from `HealthController` to `CheckServiceHealth`. The test fixture independently proved the rule catches a controller that injects `CoreSessionIntrospection` and `ReadQuestionCatalog`. The production application/domain rule passed before the refactor; separate fixtures proved it rejects an application dependency on `JdbcQuestionCatalog` and a domain dependency on Spring `@Component`.

## Changes and behavior

Added `PracticeQuestionInputPort` and `PracticeQuestionUseCase`. The use case calls the session output port first, reads the available question, applies unexpected-query and choice validation, checks the Core block decision, rereads the catalog, and retries once after a revision change. It validates the choice again against each changed revision. A stable block and a second revision change retain their existing conflict outcomes. Core/session and catalog failures propagate without producing a practice result. Answer details are returned only after the unblocked decision and matching revision.

`QuestionController` keeps Jackson parsing and HTTP response mapping at the inbound edge. The practice result is an application model mapped to the existing response shape. Moved the semantic blocked-practice exception into the application layer for the existing handler to map; the unavailable and invalid-session adapter failures remain mapped by the same handler. Added a health input port implemented by `CheckServiceHealth`, and changed the health controller to depend on it.

The direct `PracticeQuestionInputPortTests` use only port substitutes and no Spring context. They check session/lookup/validation/block/reread order, changed-revision correction, choice revalidation, the two-attempt bound, stable blocked behavior, and propagation of dependency failures.

## Verification

Before production changes, the command above failed only on the expected controller violations; the app/domain production rule and both negative-fixture tests passed.

After the refactor:

- The focused new and accumulated rules plus direct practice tests passed:

  ```sh
  bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.controllers depend on input ports instead of use cases and output ports' --tests 'br.com.ajadigital.questions.ArchitectureTests.application and domain exclude frameworks and adapters' --tests 'br.com.ajadigital.questions.ArchitectureTests.controller dependency rule rejects practice dependencies' --tests 'br.com.ajadigital.questions.ArchitectureTests.application and domain dependency rule rejects framework and adapter imports' --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog read handlers call named input ports' --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog read rule rejects direct reader call from list handler' --tests 'br.com.ajadigital.questions.catalog.PracticeQuestionInputPortTests'
  ```
- `bash ./gradlew check` from `services/questions` — passed, including all accumulated ArchUnit rules, Spotless, detekt, and baseline Questions HTTP/database characterization tests. Test XML reported **51 tests, 0 failures, 0 errors, 0 skipped**. PostgreSQL/Testcontainers and the local Core HTTP stub were available.
- `git diff --check` — passed.

The focused tests cover the core operation traces: `ListQuestions` / `CatalogInputPortTests`, `GetQuestion` / `CatalogInputPortTests`, `ReadQuestionSnapshots` / `CatalogInputPortTests` and `QuestionsApplicationTests`, and `PracticeQuestionUseCase` / `PracticeQuestionInputPortTests`. The baseline integration tests also retain both practice conflict envelopes, Core outage mapping, validation precedence, and revision changes during Core calls.

## Independent review trace

The independent reviewer traced each public/private operation from its input port through its owning use case to the output ports:

| Operation | Input port → use case → output ports | Supporting tests |
| --- | --- | --- |
| List | `ListQuestionsInputPort` → `ListQuestions` → session introspection and question catalog | `CatalogInputPortTests`, `QuestionsApplicationTests` |
| Get | `GetQuestionInputPort` → `GetQuestion` → session introspection and question catalog | `CatalogInputPortTests`, `QuestionsApplicationTests` |
| Snapshots | `ReadQuestionSnapshotsInputPort` → `ReadQuestionSnapshots` → question catalog | `CatalogInputPortTests`, `QuestionsApplicationTests` |
| Practice | `PracticeQuestionInputPort` → `PracticeQuestionUseCase` → session introspection and question catalog | `PracticeQuestionInputPortTests`, `QuestionsApplicationTests` |

The practice review confirmed through the direct no-Spring input-port test that `PracticeQuestionUseCase` owns the block check, catalog reread, choice revalidation after a revision change, and retry decision with a two-attempt bound. The database reviewer approved with no findings; concurrent catalog changes are simulated by the output-port substitute and the existing PostgreSQL-backed HTTP characterization tests.
