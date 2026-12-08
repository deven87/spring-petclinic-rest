# Design Review: Optional Owner Email Field (EPMCDMETST-77231) - Re-review of revised architecture.md

## Findings
- ✓ Correctness (Critical, RESOLVED): `updateOwner` manual copy. Verified in `rest/controller/v1/OwnerRestControllerV1.java` (lines 118-122): fields are copied by setter and OwnerMapper is not used for the entity. The architecture now adds `setEmail(...)`, which is correct. Status: ACCEPTED
- ✓ API contract (Critical, RESOLVED): PUT 204 vs openapi 200. Verified: the controller returns `ResponseEntity<>(body, NO_CONTENT)` (line 124), so the body is dropped. The 204 is kept and the mismatch with `openapi.yml` (200 with Owner) is recorded as a known limitation. Status: ACCEPTED
- ✓ Validation (Critical, RESOLVED): pinned `@Email` message with `format: email` dropped. The `x-field-extra-annotation` mechanism is already used in `openapi.yml` (PetAgeValidation). `openApiNullable=false` in `pom.xml`, so `nullable: true` yields a plain `String`. Status: ACCEPTED
- ✓ Persistence (Critical, RESOLVED): all 5 JDBC SELECT lists. Verified lines 86, 101, 125, 186 and 201 are explicit column lists, and the UPDATE at line 159 is explicit. The architecture lists all of them. Status: ACCEPTED
- ✓ Deployment (Critical, RESOLVED): ALTER for persistent DBs. Verified that mysql, postgres and h2 use `CREATE TABLE IF NOT EXISTS`. The ALTER, ordering rule and rollback are documented. The hsqldb schema drops the tables and recreates them (no ALTER needed). Status: ACCEPTED
- ⚠ Requirements alignment (Medium): FR3 says `format email` and FR4/AC1/AC3 say the PUT response contains `email`. The design intentionally deviates in both places (no `format`, PUT returns 204), but `requirements.md` still states the original wording. Verification may later fail against the literal requirements. — Recommendation: amend `requirements.md` (FR3, FR4, AC1, AC3) to match, or record an explicit waiver in the PR description — Effort: S — Status: ACCEPTED
- ⚠ Operational (Medium): the ALTER is manual and lives only in the PR description. An app deployed before the ALTER fails every owner query. — Recommendation: add the ALTER to the README or deployment notes as well as the PR, and note it as a release blocker in the PR checklist — Effort: S — Status: ACCEPTED
- ⚠ Accuracy (Low): the architecture gives the controller path as `rest/controller/OwnerRestControllerV1.java`, but the real path is `rest/controller/v1/OwnerRestControllerV1.java`. The test path likely has the same error. — Recommendation: use the correct paths during implementation (`find` before editing) — Effort: S — Status: ACCEPTED
- ⚠ Testing (Low): the jdbc profile check for list/paged endpoints is "test or manual". The five SELECTs are easy to miss. — Recommendation: make it an automated test, for example a repository test under the jdbc profile covering `findAll`, `findByLastName` and `findById` with a non-null email — Effort: S — Status: ACCEPTED
- ⚠ Privacy (Low): email is PII and appears in the error `rejected value` and in DEBUG logs. — Recommendation: the architecture already notes a limit on logging. Optionally leave it as is, since the advice format must not change — Effort: S — Status: DEFERRED
- ✓ Security, Scalability: parameterized SQL, bounded length (254), nullable column with no index or unique constraint, no new dependencies. No concerns.

## Approved Design Decisions
| Decision | Rationale |
|----------|-----------|
| Declare email once in `openapi.yml` with `minLength 1`, `maxLength 254`, `x-field-extra-annotation` `@Email` | DTO and contract stay in sync, the pinned message is guaranteed, and there is no duplicate `@Email` |
| Manual `setEmail` in PUT | The controller does not use the mapper for updates |
| Keep PUT at 204 | Existing tests and behavior (NFR1) |
| Nullable `email VARCHAR(254)` with no default or unique constraint | Old rows and `data.sql` stay valid |
| ALTER-before-deploy plus rollback documented | There is no migration tool |

## Known Limitations & Risks
- PUT returns 204 with no body, while openapi documents 200 (pre-existing).
- Empty and over-length email return the default Size message, not the pinned one.
- PUT without `email` clears a stored email.
- `@Email` is lenient (accepts `a@b`).
- Persistent DBs need a manual ALTER before deploying.

## Summary
Critical: 0 (5 previous Critical findings resolved), Medium: 2, Low: 3 - Status: APPROVED WITH RECOMMENDATIONS
