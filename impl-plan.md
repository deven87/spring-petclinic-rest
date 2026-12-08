# Implementation Plan: Optional Owner Email (EPMCDMETST-77231)

Paths below are verified against the code. The controller is `rest/controller/v1/OwnerRestControllerV1.java`; architecture.md omitted `v1/`. All paths are under `src/main/java/org/springframework/samples/petclinic/` or `src/test/java/org/springframework/samples/petclinic/` unless they start with `src/main/resources`. Each task is one commit and must pass `./mvnw test` (via `post-implementation.sh`).

## Task Breakdown
**Task 1.1:** Amend requirements.md wording — Blocked by: none — Blocks: none — Complexity: S — Files: requirements.md
Design-review rec 4. Edit FR3 (drop `format email`; use `minLength 1`, `maxLength 254`, `@Email` with the pinned message). Edit FR4, AC1 and AC3 so that POST returns the email in its response and PUT returns 204 with the email verified by a follow-up GET. Do not change any other requirement. No tests (docs only).

**Task 2.1:** OpenAPI contract + Owner entity + schema.sql (4 profiles) — Blocked by: none — Blocks: 2.2, 3.1 — Complexity: M — Files: src/main/resources/openapi.yml, model/Owner.java, src/main/resources/db/h2/schema.sql, src/main/resources/db/hsqldb/schema.sql, src/main/resources/db/mysql/schema.sql, src/main/resources/db/postgres/schema.sql
Add `email` to `OwnerFields` as optional, nullable string with `minLength 1` and `maxLength 254`, no `format`, and `x-field-extra-annotation` carrying `@Email` with the pinned message. Add the entity field (`@Column`, `@Email`, `@Size(max=254)`, getter, setter, toString) and `email VARCHAR(254)` on `owners` in all four schemas. Run `./mvnw generate-sources` and confirm `OwnerFieldsDto` has exactly one `@Email` and one `@Size(min=1,max=254)`. Existing tests must still pass (POST and GET already map by name through MapStruct). Add an entity validation test only if an Owner validation test class exists.

**Task 2.2:** JDBC repository email support + automated jdbc test — Blocked by: 2.1 — Blocks: 4.1 — Complexity: M — Files: repository/jdbc/JdbcOwnerRepositoryImpl.java, service/clinicService/AbstractClinicServiceTests.java
Design-review rec 2. Add `email` to all five explicit owner SELECT lists (`findByLastName` plain and paged, `findById`, `findAll` plain and paged) and to the UPDATE in `save`. Leave INSERT alone because `SimpleJdbcInsert` picks it up. Add automated tests in the shared `AbstractClinicServiceTests`, so they run under ClinicServiceH2JdbcTests, ClinicServiceHsqlJdbcTests, ClinicServiceJpaTests and ClinicServiceSpringDataJpaTests. The tests save an owner with a non-null email and then assert it through `findById`, `findByLastName` (plain and paged, where the repository exposes them) and `findAll` (plain and paged). They also assert that an update persists a changed email and that a null email stays null. First check which of the paged methods `ClinicService` exposes, and cover the rest at repository level if needed.

**Task 3.1:** PUT copy + controller tests — Blocked by: 2.1 — Blocks: 4.1 — Complexity: M — Files: rest/controller/v1/OwnerRestControllerV1.java, rest/controller/OwnerRestControllerV1Tests.java
Add `currentOwner.setEmail(ownerFieldsDto.getEmail())` to `updateOwner`; POST and GET need no change. Add tests to `OwnerRestControllerV1Tests`, with the existing 204 assertion kept.
- POST with a valid email returns 201 and the body contains the email.
- POST with a null or omitted email returns 201 and email is null.
- POST with an invalid format returns 400 and the pinned message appears in `detail` or `schemaValidationErrors`.
- POST with an empty string returns 400.
- POST with 255 characters returns 400.
- PUT with a valid email returns 204, and a follow-up GET returns that email.
- PUT with an invalid email returns 400.
- PUT without an email returns 204 and the follow-up GET returns null.
- GET by id and the list return the email, and null when unset.
Check the test class's mocking style (service mocked vs real) before writing; adapt the GET assertions to it.

**Task 4.1:** Document the manual ALTER as a release blocker — Blocked by: 2.2, 3.1 — Blocks: 5.1 — Complexity: S — Files: readme.md
Design-review rec 3. Add a "Database migration: Owner email (release blocker)" section under "Database configuration" in `readme.md`. The rule is that the ALTER must run BEFORE deploying the new build on persistent MySQL/Postgres/file-based H2, and that H2/HSQLDB in-memory needs nothing. It lists the per-dialect statements and the rollback exactly as in architecture.md "Deployment Model".
- MySQL: `ALTER TABLE owners ADD COLUMN email VARCHAR(254) NULL;`
- Postgres: `ALTER TABLE owners ADD COLUMN IF NOT EXISTS email VARCHAR(254);`
- File-based H2/HSQLDB: `ALTER TABLE owners ADD COLUMN email VARCHAR(254);`
- Rollback: `ALTER TABLE owners DROP COLUMN email;`
Also note the PII/DEBUG-logging caution. Add a release-blocker checklist line for later reuse in pr-description.md (the PR step). No tests (docs only).

**Task 5.1:** Full regression and generated-DTO check — Blocked by: 4.1 — Blocks: none — Complexity: S — Files: none expected (fix-ups only)
Run `./mvnw verify` for the default H2 profile and confirm that 0 tests fail and that JaCoCo coverage stays at or above `SDLC_COVERAGE_MIN`. Confirm that `OwnerFieldsDto` is generated as specified. Fix anything found, in the owning file's task commit if still uncommitted, otherwise as a small follow-up commit.

## Workstreams
WORKSTREAM A (docs, parallel): Task 1.1
WORKSTREAM B (code): Task 2.1 → Task 2.2 (jdbc/persistence) and Task 2.1 → Task 3.1 (controller). 2.2 and 3.1 are independent of each other after 2.1.
WORKSTREAM C (docs, parallel): Task 4.1 (code-independent in content; ordered after the code so that the release note matches what shipped)
Then Task 5.1 joins all of them.

## Critical Path
Task 2.1 → Task 2.2 (or Task 3.1) → Task 4.1 → Task 5.1

Suggested commit order: 1.1, 2.1, 2.2, 3.1, 4.1, 5.1.
