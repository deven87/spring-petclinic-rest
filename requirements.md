# Requirements: Optional Email Field on Pet Owner (EPMCDMETST-77231)

## Overview
Add an optional `email` field to the `Owner` entity, validated on input and exposed through the existing owner REST API (`/api/owners`). Existing owners without an email must keep working unchanged.

## Functional Requirements
FR1: Add nullable `email` (String) to `Owner.java` with getter/setter, `@Email`-style validation (message "Email must be a valid email address") and `@Size(max = 254)`; include it in `toString`.
FR2: Add nullable `email VARCHAR(254)` column to `owners` in `schema.sql` for all DB profiles (h2, hsqldb, mysql, postgres); existing rows and `data.sql` inserts remain valid without an email.
FR3: Add optional `email` (string, format email, maxLength 254, nullable, not in `required`) to `OwnerFields` in `src/main/resources/openapi.yml` so generated DTOs and the OwnerMapper (MapStruct) map it both ways.
FR4: POST and PUT `/api/owners` accept a valid email, persist it, and return it in the response.
FR5: POST and PUT `/api/owners` reject an invalid email with HTTP 400 and message "Email must be a valid email address".
FR6: POST and PUT `/api/owners` accept a missing or null email and store null.
FR7: GET `/api/owners/{id}` (and owner list/search responses) return `email`, null if unset.
FR8: The JDBC owner repository (`JdbcOwnerRepositoryImpl`) selects, inserts and updates `email` so all repository profiles (jdbc, jpa, spring-data-jpa) behave identically.
FR9: Add unit tests for valid, invalid and null email in `OwnerRestControllerV1Tests` (and mapper/entity validation where applicable).

## Non-Functional Requirements
NFR1: Backward compatibility: requests and stored rows without `email` behave as before; no existing test regresses (`./mvnw test` passes with 0 failures).
NFR2: Email input is bounded to at most 254 characters; longer values return HTTP 400.
NFR3: Validation runs server-side via Bean Validation; no new dependencies and no unvalidated value reaches SQL (parameterized queries only).
NFR4: Coverage stays at or above the project threshold (`SDLC_COVERAGE_MIN`, default 80%).

## Acceptance Criteria
AC1: Given a valid email "john@example.com", When a client calls POST or PUT /api/owners, Then the owner is saved and the response body contains `email` = "john@example.com".
AC2: Given an invalid email "not-an-email", When a client calls POST or PUT /api/owners, Then the response is 400 with the message "Email must be a valid email address".
AC3: Given the email is omitted or null, When a client calls POST or PUT /api/owners, Then the owner is saved with email null and the response has `email` null.
AC4: Given an existing owner with an email, When a client calls GET /api/owners/{id}, Then the response includes that email; Given an owner without an email, Then `email` is null.
AC5: Given the test suite, When `./mvnw test` runs, Then the tests for valid, invalid and null email pass.
AC6: Given an email longer than 254 characters, When a client calls POST /api/owners, Then the response is 400.
AC7: Given the pre-existing seeded owners in `data.sql`, When the app starts on each DB profile, Then startup succeeds and GET /api/owners returns them with `email` null.

## Constraints & Assumptions
- Assumption: an empty string "" is treated as invalid (400) rather than coerced to null; clients omit or send null for no email.
- Assumption: max length is 254 characters.
- Assumption: `openapi.yml` is the API documentation to update; DTOs and mapper are generated/MapStruct-driven, so no hand-written DTO changes.
- Assumption: no uniqueness constraint on email and no data.sql email values required.
- Assumption: no DB migration tooling exists; schema.sql changes only (in-memory/recreated DBs).
- Assumption: the 400 message is delivered through the existing `ExceptionControllerAdvice` error response format.
- Constraint: keep changes minimal; the Pet/Visit APIs are unchanged.
