# Questions golden path issue #2 evidence

## Architecture rule

Added an ArchUnit rule using the production class importer and selecting every class annotated with `@RestController`. It requires each REST controller to reside in the catalog or health inbound controller package. Separate annotation-based rules pin the existing catalog controllers to catalog and the health controller to health. Production selectors assert that all three current controllers are present. A misplaced-package fixture proves the general rule rejects a controller outside both feature packages; a `HealthController` fixture under catalog proves the ownership rule rejects a controller in the wrong allowed feature package. The latter has an inactive Spring profile so component scanning does not register the fixture during integration tests. The source-based controller check also scans `*Controller.kt` files throughout the Questions source root, including root-package controllers.

Before moving production classes, ran from `services/questions`:

```sh
bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.catalog and health controllers live in feature inbound packages'
```

The test failed as intended and reported:

- `br.com.ajadigital.questions.QuestionController` outside `..catalog.adapters.in.controllers..`.
- `br.com.ajadigital.questions.InternalQuestionSnapshotController` outside `..catalog.adapters.in.controllers..`.
- `br.com.ajadigital.questions.HealthController` outside `..health.adapters.in.controllers..`.

After the moves, ran from `services/questions`:

```sh
bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.all rest controllers live in a feature inbound package'
bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.rest controller package rule rejects misplaced controllers'
bash ./gradlew test --tests 'br.com.ajadigital.questions.ArchitectureTests.health ownership rule rejects controller in catalog package'
```

All passed. The fixtures confirm that the rules reject both a controller outside the inbound packages and a health controller in the catalog inbound package.

## Changes and behavior

Moved catalog domain types, application service and output ports, Core HTTP and JDBC adapters, and inbound controllers into the `catalog` feature. Moved health readiness, application service, port, JDBC probe, and inbound controller into `health`. Split the public and private catalog controllers, HTTP request/response models, response models, exception handler, and exception classes into matching files. Moved the origin filter under the shared inbound adapter package and extracted bean wiring into `QuestionsConfiguration`; `QuestionsApplication` remains at the component-scan root.

The controller methods, route mappings, Core request logic, SQL, readiness decision, origin policy, and Spring bean definitions were relocated mechanically. No schema or public/private HTTP contract changed.

Questions uses escaped Kotlin package segment `` `in` `` for the target adapter packages. Added the same ktlint `package-name` rule override used by Core so Spotless can validate these package names.

## Verification

From `services/questions`:

- `bash ./gradlew compileTestKotlin` — passed.
- Focused production, feature-ownership, and negative-fixture ArchUnit tests above — passed after the move.
- `bash ./gradlew check` — passed, including detekt, Spotless, compilation, integration tests and Spring context startup/shutdown. Test XML reported **34 tests, 0 failures/errors**; the issue #1 baseline had 31 tests before the issue #2 architecture tests.
- `git diff --check` — passed.

Docker/Testcontainers and PostgreSQL were available for the check run. The integration suite used its local Core HTTP stub. No infrastructure-dependent checks were skipped.
