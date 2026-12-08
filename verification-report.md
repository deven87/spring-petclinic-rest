# Verification Report: Optional Owner Email (EPMCDMETST-77231)

Note: `.claude/hooks/pre-pr.sh` is not installed in this target (`.claude/hooks/` is empty), so `--checks-only` could not run. Equivalent evidence was gathered by running `./mvnw -B verify` directly (unit + integration + JaCoCo check). The OWASP scan was not run.

## Test Results
Unit + Integration: 265/265 PASS (0 failures, 0 errors, 0 skipped), `./mvnw -B verify` BUILD SUCCESS.
Includes the four `ClinicService*Tests` classes (39/39 each: H2 JDBC, HSQL JDBC, JPA, Spring Data JPA) and `shouldFindOwnersPage`.
Only the default profile set was exercised; MySQL and PostgreSQL profiles were not run.

## Code Coverage
Line: 85.5% (1353 covered / 230 missed, from `target/site/jacoco/jacoco.xml`) (target 80% per `SDLC_COVERAGE_MIN`).
The pom's JaCoCo `check` goal (line >= 85%, branch >= 66%) also passed.
Branch % was not read separately beyond the passing check.

## Security Scan
scan not available: `pre-pr.sh` is missing and the pom has no OWASP dependency-check plugin; no scan was run. Vulnerabilities: unknown.
NFR3 is supported by code inspection only: no new dependencies and parameterized JDBC queries.

## API Endpoint Testing
Tests are in `OwnerRestControllerV1Tests` (MockMvc with `@WithMockUser`). The app was not started.
- [✓] POST /api/owners: success / invalid input / no auth NOT tested — `testCreateOwnerWithValidEmail`, `testCreateOwnerWithInvalidEmail`, `testCreateOwnerWithEmptyEmail`, `testCreateOwnerWithTooLongEmail`
- [✓] PUT /api/owners/{id}: success / invalid input / no auth NOT tested — `testUpdateOwnerWithValidEmailThenGet`, `testUpdateOwnerWithInvalidEmail`, `testUpdateOwnerWithEmptyOrTooLongEmail`
- [✓] GET /api/owners/{id} and list: success only — `testGetOwnerAndListReturnEmail`
- No 401/403 test exists for the owner endpoints (`isUnauthorized`/`isForbidden` appear nowhere in `src/test`). This is a gap and was not exercised. Auth behavior is unchanged by this feature.

## Acceptance Criteria
- [x] AC1 valid email on POST/PUT — proven by: `testCreateOwnerWithValidEmail`, `testUpdateOwnerWithValidEmailThenGet`, `testCreateOwnerWith254CharEmail`, `AbstractClinicServiceTests.shouldPersistAndReturnOwnerEmailOnAllReadPaths`, `shouldUpdateOwnerEmailAndKeepNullWhenUnset`
- [x] AC2 invalid email gives 400 and the message — proven by: `testCreateOwnerWithInvalidEmail`, `testUpdateOwnerWithInvalidEmail`, `ValidatorTests.shouldNotValidateOwnerWithInvalidEmail`
- [x] AC3 null or omitted email saved as null — proven by: `testCreateOwnerWithNullEmail`, `testCreateOwnerWithOmittedEmail`, `testUpdateOwnerWithoutEmailClearsEmail`, `ValidatorTests.shouldValidateOwnerWithValidOrNullEmail`
- [x] AC4 GET returns the email, or null if unset — proven by: `testGetOwnerAndListReturnEmail`, `shouldPersistAndReturnOwnerEmailOnAllReadPaths` (all read paths)
- [x] AC5 the suite passes with valid/invalid/null email tests — proven by: the 265/265 run above
- [x] AC6 over 254 characters gives 400 on POST — proven by: `testCreateOwnerWithTooLongEmail` (255 chars), `ValidatorTests.shouldNotValidateOwnerWithEmailLongerThan254`
- [~] AC7 seeded owners start with email null — proven by: `AbstractClinicServiceTests.shouldReturnNullEmailForSeededOwners` on H2 JDBC, HSQL JDBC, JPA and Spring Data JPA. MySQL and PostgreSQL startup was NOT run.

AC 6 of 7 fully verified; AC7 partially (H2/HSQLDB only).

## Carried-Forward Items
- **code-review Medium 1 (DEFERRED):** the non-transactional email tests leave rows 'Emailtest' and 'Emailupdate' behind. Re-checked: the full suite still passes, including `shouldFindOwnersPage` (`totalElements == 10`), in this run's test order. Risk remains: it can become order-dependent. Follow-up: add an `@AfterEach` cleanup in `AbstractClinicServiceTests`.
- **code-review Low 3 (limitation):** the PUT-then-GET controller tests use a mocked service. Persistence is proven by `AbstractClinicServiceTests` (reads the DB via `jdbcTemplate`), not by the controller tests. There is no end-to-end HTTP-to-DB test.
- **Release blocker (readme.md, "Database migration: Owner email"):** `schema.sql` uses `CREATE TABLE IF NOT EXISTS`, so persistent MySQL, PostgreSQL and file-based H2/HSQLDB databases need a manual `ALTER TABLE owners ADD COLUMN email VARCHAR(254)` BEFORE deploying, or every owner query fails. In-memory databases are unaffected. This was not executed here.
- Known: PUT returns 204 with no body, so "PUT response contains email" is verified via follow-up GET (see architecture.md).

## Performance
not measured

## Summary
Status: READY FOR PRODUCTION, conditional on the release blocker. Tests (265/265) and coverage (85.5% vs 80%) pass.
Not verified: the security scan, MySQL/PostgreSQL profiles and 401/403 tests.
The manual ALTER must be run on persistent databases before deploy.
