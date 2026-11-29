# Questions golden path issue #5 evidence

Questions uses the existing Spotless ktlint `1.7.1` and detekt `2.0.0-alpha.3` plugins and configurations already present in its build. They match Core. The ktlint `package-name` rule is disabled for the same Kotlin syntax reason documented in Core: inbound adapter packages use the escaped package segment `` `in` ``. No additional lint exception or production lint fix was needed.

Added Konsist `0.17.3`, matching Core, and ported the applicable Core source conventions: domain imports cannot depend on Spring, persistence, or adapters; injected dependencies must be constructor parameters; controller endpoints must expose transport data rather than internal domain, application, adapter, or persistence types. ArchUnit dependency tests remain enabled.

`QuestionsKonsistTests` includes negative examples for each convention before checking production sources. The domain-import example is the existing `DomainFrameworkDependency` fixture; new fixtures cover member injection and a controller returning `Question`. Production assertions and fixture checks call the same extracted violation functions, so each representative fixture must produce a violation under the enforced rule.

## Verification

All commands ran from `services/questions`. The checked-in wrapper is not executable (`./gradlew` exits 126 with `Permission denied`), so the equivalent `bash ./gradlew` invocation was used.

- `bash ./gradlew spotlessCheck detekt` — passed. Spotless and detekt reported `UP-TO-DATE`.
- `bash ./gradlew test --tests 'br.com.ajadigital.questions.QuestionsKonsistTests'` — passed after the shared-rule fixture change, 4 tests, 0 failures/errors/skips.
- `bash ./gradlew check --dry-run` — passed and showed `detekt`, `spotlessCheck`, compilation, `test`, and `check` in the normal task graph.
- `bash ./gradlew check` — passed after the shared-rule fixture change. The test report contains 55 tests across all Questions test classes, including 10 `ArchitectureTests`, 4 Konsist tests, and 25 application tests; 0 failures/errors/skips.

Gradle reported its normal plugin configuration check as `SKIPPED` and Java compile tasks as `NO-SOURCE`; no tests were skipped and no infrastructure-dependent check failed. `detektTest` remains disabled by the existing Core-matched build configuration.
