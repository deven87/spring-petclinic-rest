# Architecture: Optional Owner Email Field (EPMCDMETST-77231)

## System Overview
Add an optional, nullable `email` attribute to the existing Owner resource. It is declared once in `openapi.yml` (generating the DTOs), mapped by MapStruct, persisted by all three repository profiles, and validated server-side with Bean Validation. No new endpoints, layers or dependencies.

## Architecture Diagram
```mermaid
graph TB
    Client -->|POST/PUT/GET /api/owners| Controller[OwnerRestController]
    OpenAPI[openapi.yml OwnerFields] -.generates.-> DTO[OwnerDto / OwnerFieldsDto]
    Controller -->|"@Valid body"| DTO
    DTO --> Mapper[OwnerMapper MapStruct]
    Mapper --> Entity[Owner entity]
    Entity --> Service[ClinicServiceImpl]
    Service --> Repo["OwnerRepository: jdbc / jpa / spring-data-jpa"]
    Repo --> DB[("owners.email column: h2 / hsqldb / mysql / postgres")]
    Controller -.400 on invalid.-> Advice[ExceptionControllerAdvice]
    Advice --> Client
```

## Components
### Owner API contract (OpenAPI)
- Purpose: Add optional `email` (string, format email, maxLength 254, nullable, not in `required`) to `OwnerFields` (FR3). Generated DTO carries `@Email` and `@Size(max=254)`, which the controller's `@Valid` enforces for POST/PUT (FR4-FR6, NFR2).
- Location: `src/main/resources/openapi.yml`

### Owner entity
- Purpose: Add nullable `email` field with `@Column(name="email")`, `@Email(message="Email must be a valid email address")`, `@Size(max=254)`, getter/setter, and `toString` entry (FR1). No `@NotEmpty`, so null is valid. Keeps JPA/spring-data-jpa profiles working with no further code.
- Location: `src/main/java/org/springframework/samples/petclinic/model/Owner.java`

### Database schema
- Purpose: Add `email VARCHAR(254)` (nullable, no default, no unique) to `owners` in each profile; `data.sql` is untouched so seeded owners get null (FR2, AC7).
- Location: `src/main/resources/db/{h2,hsqldb,mysql,postgres}/schema.sql`

### JdbcOwnerRepositoryImpl
- Purpose: Add `email` to the three SELECT column lists (`findByLastName` x2, `findById`) and to the UPDATE statement in `save`. Insert uses `BeanPropertySqlParameterSource` plus `SimpleJdbcInsert`, which picks up the new column automatically. All stays parameterized (FR8, NFR3).
- Location: `src/main/java/org/springframework/samples/petclinic/repository/jdbc/JdbcOwnerRepositoryImpl.java`

### OwnerMapper and error handling
- Purpose: OwnerMapper needs no code change; MapStruct maps `email` by name once DTO and entity both have it (FR3, FR7). `ExceptionControllerAdvice` already turns `MethodArgumentNotValidException` into a 400 ProblemDetail, so no change is needed (FR5).
- Location: `src/main/java/org/springframework/samples/petclinic/mapper/OwnerMapper.java`, `.../rest/advice/ExceptionControllerAdvice.java`

### Tests
- Purpose: Valid, invalid, null, empty and over-length email cases in the controller tests; entity validation and mapper round-trip where applicable (FR9, AC5-AC6).
- Location: `src/test/java/org/springframework/samples/petclinic/rest/controller/OwnerRestControllerV1Tests.java` (plus mapper/entity tests if present)

## Technology Stack
| Layer | Technology | Why |
|-------|-----------|-----|
| API contract | OpenAPI 3 + openapi-generator | Project is OpenAPI-first; DTOs are generated, so one edit covers the contract and DTO |
| Validation | Jakarta Bean Validation (`@Email`, `@Size`) | Already in use (`@Pattern` on telephone); NFR3 forbids new dependencies |
| Mapping | MapStruct | Existing mapper maps same-named fields, so no code needed |
| Persistence | Plain `schema.sql`, nullable column | No migration tool exists; nullable keeps old rows and `data.sql` valid |
| JDBC access | NamedParameterJdbcTemplate | Existing pattern; parameterized, so no SQL injection risk |

## Data Flow
Write: client sends JSON, the controller `@Valid` checks the DTO (format email, max 254), invalid input raises `MethodArgumentNotValidException`, and `ExceptionControllerAdvice` returns 400. Valid input is mapped to `Owner` by OwnerMapper, then goes through `ClinicServiceImpl` to the active repository, which writes `email` (null if omitted). The saved entity is mapped back and returned with `email`.
Read: the repository selects `email`, the mapper emits it, and the response shows `email: null` when unset.

## API Design
### POST /api/owners
- Body: `OwnerFields` plus optional `email` (string, email format, max 254, nullable).
- Success: 201 with the Owner body including `email` (null if omitted).
- Error: 400 for invalid, empty-string or over-length email. The response is the existing ProblemDetail with a validation message naming field `email`.

### PUT /api/owners/{ownerId}
- Params: `ownerId` path (int). Body: same as POST.
- Success: 204 with no body, as in the current contract; a later GET returns the updated `email`. Confirm against the current controller in the plan.
- Error: 400 for invalid email; 404 if the owner is not found (unchanged).

### GET /api/owners/{ownerId} (and GET /api/owners list/search)
- Success: 200 with `email` in each owner (null if unset).
- Error: 404 unknown id (unchanged).

Risk to resolve in the plan: FR5 requires the literal message "Email must be a valid email address". The generated DTO's default `@Email` message is different, and the advice formats it as `Field 'email' <message> (rejected value: ...)`. Pin the message on the DTO field (via an `x-field-extra-annotation` in `openapi.yml`, or the generator's message settings) and assert it in tests. Do not change the advice format, which would affect other fields.

## Integration Points
None. The Pet and Visit APIs and other external systems are unaffected.

## Deployment Model
Unchanged (Spring Boot app, Docker and docker-compose profiles). The schema is recreated from `schema.sql` on start. Any long-lived external DB needs a manual `ALTER TABLE owners ADD COLUMN email VARCHAR(254)`, because there is no migration tooling (out of scope).
