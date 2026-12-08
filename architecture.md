# Architecture: Optional Owner Email Field (EPMCDMETST-77231)

## System Overview
Add an optional, nullable `email` attribute to the existing Owner resource. It is declared once in `openapi.yml` (generating the DTOs), mapped by MapStruct for POST/GET, copied by hand in the PUT controller method, persisted by all three repository profiles, and validated server-side with Bean Validation. No new endpoints, layers or dependencies.

## Architecture Diagram
```mermaid
graph TB
    Client -->|POST /api/owners| Controller[OwnerRestControllerV1]
    Client -->|PUT /api/owners/id| Controller
    Client -->|GET /api/owners| Controller
    OpenAPI[openapi.yml OwnerFields] -.generates.-> DTO[OwnerDto / OwnerFieldsDto]
    Controller -->|"@Valid body"| DTO
    DTO -->|POST: toOwner| Mapper[OwnerMapper MapStruct]
    DTO -->|"PUT: manual setEmail"| Entity[Owner entity]
    Mapper --> Entity
    Entity --> Service[ClinicServiceImpl]
    Service --> Repo["OwnerRepository: jdbc / jpa / spring-data-jpa"]
    Repo --> DB[("owners.email column: h2 / hsqldb / mysql / postgres")]
    Controller -.400 on invalid.-> Advice[ExceptionControllerAdvice]
    Advice --> Client
```

## Components
### Owner API contract (OpenAPI)
- Purpose: In `OwnerFields` add optional `email` (FR3), not in `required`. Schema: type string, nullable, `minLength: 1`, `maxLength: 254`, NO `format: email` (the generator would emit a default-message `@Email`, and a second `@Email` from `x-field-extra-annotation` would be a duplicate and fail compilation). State the email format in the description and example. Add `x-field-extra-annotation: "@jakarta.validation.constraints.Email(message = \"Email must be a valid email address\")"`. Result on `OwnerFieldsDto`: `@Size(min=1,max=254)` plus `@Email` with the pinned message. `minLength: 1` is needed because `@Email` accepts "" (FR4-FR6, NFR2). Verify the generated DTO after `generate-sources`. No global `ValidationMessages.properties` override; do not change the advice format.
- Location: `src/main/resources/openapi.yml`

### OwnerRestControllerV1 (changed)
- Purpose: `updateOwner` copies fields onto the entity by hand (address, city, firstName, lastName, telephone) and does not use OwnerMapper. Add `currentOwner.setEmail(ownerFieldsDto.getEmail())`, otherwise PUT silently drops email (FR4, FR6). A PUT without email sets null (full-replace semantics, same as other fields). POST and GET need no controller change (they use OwnerMapper). Status codes unchanged.
- Location: `src/main/java/org/springframework/samples/petclinic/rest/controller/OwnerRestControllerV1.java`

### Owner entity
- Purpose: Add nullable `email` with `@Column(name="email")`, `@Email(message="Email must be a valid email address")`, `@Size(max=254)`, getter/setter and `toString` entry (FR1). No `@NotEmpty`, so null is valid. Entity `@Email` also allows ""; that is unreachable via the API because the DTO rejects it. Keeps JPA/spring-data-jpa profiles working with no further code.
- Location: `src/main/java/org/springframework/samples/petclinic/model/Owner.java`

### Database schema
- Purpose: Add `email VARCHAR(254)` (nullable, no default, no unique) to `owners` in each profile; `data.sql` untouched so seeded owners get null (FR2, AC7). Because `schema.sql` uses `CREATE TABLE IF NOT EXISTS`, existing persistent MySQL/Postgres volumes do NOT gain the column; see Deployment Model for the ALTER and rollback.
- Location: `src/main/resources/db/{h2,hsqldb,mysql,postgres}/schema.sql`

### JdbcOwnerRepositoryImpl
- Purpose: Add `email` to all five explicit owner SELECT column lists (approx. lines 86 and 101 by last name plain/paged, 125 by id, 186 and 201 `findAll` plain/paged) and to the UPDATE statement in `save`. Missing any SELECT makes the jdbc profile return `email: null` on that endpoint (FR7, FR8). INSERT is automatic: `SimpleJdbcInsert` has no `usingColumns` and `BeanPropertySqlParameterSource` supplies the property. All SQL stays parameterized (NFR3).
- Location: `src/main/java/org/springframework/samples/petclinic/repository/jdbc/JdbcOwnerRepositoryImpl.java`

### OwnerMapper and error handling (unchanged)
- Purpose: OwnerMapper needs no code change; it ignores only `id` and `pets`, so `email` maps by name in both directions (FR3, FR7). `ExceptionControllerAdvice` already turns `MethodArgumentNotValidException` into a 400 ProblemDetail rendering `Field 'email' <message> (rejected value: ...)`; no change (FR5).
- Location: `src/main/java/org/springframework/samples/petclinic/mapper/OwnerMapper.java`, `.../rest/advice/ExceptionControllerAdvice.java`

### Tests
- Purpose: Controller tests for valid, invalid-format, null/omitted, empty and 255-char email. Assert the pinned message appears in `schemaValidationErrors` or `detail` for invalid format; empty and over-length carry the default Size message. PUT test asserts 204 then reads email back via GET. A jdbc-profile test or manual check of list and paged endpoints. Entity/mapper round-trip where applicable (FR9, AC5-AC6).
- Location: `src/test/java/org/springframework/samples/petclinic/rest/controller/OwnerRestControllerV1Tests.java` (plus mapper/entity tests if present)

## Technology Stack
| Layer | Technology | Why |
|-------|-----------|-----|
| API contract | OpenAPI 3 + openapi-generator | Project is OpenAPI-first; DTOs are generated, so one edit covers contract and DTO |
| Validation | Jakarta Bean Validation (`@Email`, `@Size`) via `x-field-extra-annotation` | Already in use (`@Pattern` on telephone); pins the required message without a global override; NFR3 forbids new dependencies |
| Mapping | MapStruct (POST/GET) plus manual copy (PUT) | Existing mapper maps same-named fields; PUT already uses manual setters, so follow it |
| Persistence | Plain `schema.sql`, nullable column | No migration tool exists; nullable keeps old rows and `data.sql` valid |
| JDBC access | NamedParameterJdbcTemplate | Existing pattern; parameterized, so no SQL injection risk |

## Data Flow
Write (POST): client sends JSON, the controller `@Valid` checks the DTO (`@Size` 1..254, `@Email`); invalid input raises `MethodArgumentNotValidException` and `ExceptionControllerAdvice` returns 400. Valid input is mapped to `Owner` by OwnerMapper, then goes through `ClinicServiceImpl` to the active repository, which writes `email` (null if omitted). The saved entity is mapped back and returned with `email`.
Write (PUT): same validation; the controller loads the existing owner, copies fields including `email` by hand, saves, and returns 204 with no body.
Read: the repository selects `email`, the mapper emits it, and the response shows `email: null` when unset.

## API Design
### POST /api/owners
- Body: `OwnerFields` plus optional `email` (string, 1..254 chars, valid email, nullable).
- Success: 201 with the Owner body including `email` (null if omitted).
- Error: 400 ProblemDetail for invalid, empty-string or over-length email. Invalid format carries "Email must be a valid email address"; empty/over-length carry the default Size message (FR5 pins the message only for invalid format).

### PUT /api/owners/{ownerId}
- Params: `ownerId` path (int). Body: same as POST. Omitting email sets it to null (full replace).
- Success: 204 with no body (current controller behavior; existing tests assert `isNoContent()`). Do not change the status (NFR1). The update is verified by a follow-up GET.
- Limitation: requirements wording "PUT response contains email" cannot hold for PUT; scope it to POST and GET. `openapi.yml` documents 200 with an Owner body for `updateOwner`, a pre-existing contract/code mismatch recorded as a known limitation (fixing the doc is optional, separate change).
- Error: 400 for invalid email; 404 if the owner is not found (unchanged).

### GET /api/owners/{ownerId} (and GET /api/owners list/search)
- Success: 200 with `email` in each owner (null if unset).
- Error: 404 unknown id (unchanged).

## Integration Points
None. The Pet and Visit APIs and other external systems are unaffected.

## Deployment Model
Unchanged (Spring Boot app, Docker and docker-compose profiles). In-memory H2/HSQLDB are recreated from `schema.sql` on start. Persistent MySQL/Postgres volumes keep the old table (`CREATE TABLE IF NOT EXISTS`), and the new build would fail with "unknown column email" on every owner query. Rule: apply the ALTER BEFORE deploying the new build. Put these statements in the PR description and deployment notes:
- MySQL: `ALTER TABLE owners ADD COLUMN email VARCHAR(254) NULL;`
- Postgres: `ALTER TABLE owners ADD COLUMN IF NOT EXISTS email VARCHAR(254);`
- H2/HSQLDB (only if a file-based DB is used): `ALTER TABLE owners ADD COLUMN email VARCHAR(254);`
- Rollback: `ALTER TABLE owners DROP COLUMN email;` Old code ignores the column, so rolling back the app alone (leaving the column) is safe.

## Known Limitations
- PUT returns 204 with no body; `email` is verified by GET. OpenAPI says 200 (pre-existing mismatch).
- Empty and over-length email return the default Size message, not the pinned one.
- PUT without `email` clears a stored email.
- `@Email` is lenient (accepts `a@b`), acceptable per requirements.
- Email is PII and is logged at DEBUG via binding errors; do not raise that logger to INFO or log owner emails elsewhere.
