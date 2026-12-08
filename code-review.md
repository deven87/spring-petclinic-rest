# Code Review: Optional Owner Email (EPMCDMETST-77231)

Scope: d5c43d5..HEAD (Task 1.1 to 6.2, including fix commits 6.1 b69ff4b and 6.2 ecb7cbd). Re-review. I ran only `ClinicService*Tests` to check a suspected ordering problem (39/39 pass per class). I did not run the full suite.

## Checklist Results
- Correctness: ✓ FR1-FR9 and AC1-AC7 are implemented and covered. AC6 (over-length returns 400) and the 254-character boundary are now tested.
- Security: ✓ JDBC SQL stays parameterized. Input is bounded (`maxLength 254`, `@Email`, `@Size`). No new dependencies and no secrets.
- Error handling: ✓ Invalid, empty and over-length emails return 400 on POST and PUT. Null and omitted emails are accepted.
- Test coverage: ✓ Valid, invalid, null, omitted, empty, 254 and 255+ characters are covered on POST. PUT is covered for valid, invalid, empty, over-length and clear. Entity validation and all four repository profiles are covered.
- Clarity: ⚠ Minor style nits, see Low.
- DRY: ⚠ The `performPost` helper exists but most tests still repeat the inline `post(...)` chain. See Low 2.
- Dependencies: ✓ None added.

## Previous findings
- **Medium 1 (persistence-context cache masking): RESOLVED.** Task 6.1 asserts through `jdbcTemplate` (`emailInDb`) straight after each save. It then calls `clearCache()` before every read-back. `clearCache()` is `entityManager.clear()` in the JPA and spring-data-jpa subclasses and a no-op for JDBC. Because the DB is queried directly, a missing `@Column` or schema problem now fails the test.
- **Low 1 (boundary tests): RESOLVED.** Task 6.2 added:
  - `testCreateOwnerWith254CharEmail`
  - `testUpdateOwnerWithEmptyOrTooLongEmail`
  - `ValidatorTests.shouldValidateOwnerWithEmailOfExactly254Characters`
  - 250+`@b.com` (256 characters) and 255-character cases on POST and PUT.
- **Low 2 (duplicated constraints, `a@b` accepted):** Unchanged. Spec-mandated (FR1, FR3), note only.
- **Low 3 (coverage unverified, NFR4):** Open by design. Verification runs `pre-pr.sh --checks-only`.

## Agent note: email tests are not `@Transactional`
The note is accurate. `shouldPersistAndReturnOwnerEmailOnAllReadPaths` and `shouldUpdateOwnerEmailAndKeepNullWhenUnset` are deliberately non-transactional, so the writes commit and are never rolled back. They leave two committed owners behind, "Emailtest" and "Emailupdate".

This can pollute other tests, so I am flagging it as Medium 1:
- `shouldFindOwnersPage` asserts `getTotalElements() == 10` and `getTotalPages() == 4`.
- If either email test runs first, the count is 12 and the test fails.
- `shouldFindAllOwners` and the `Davis` and `Schultz` lookups use specific names or ids, so they are unaffected.
- The suite passes today only because JUnit 5's default method order, which is deterministic but not obvious, happens to run the paging test first. I confirmed 39/39 pass on all four classes.
- The order depends on method-name hashes. Adding, renaming or removing a test, or a JUnit upgrade, can flip it into a failure that looks unrelated to email.
- The `hsqldb` profile uses `jdbc:hsqldb:mem:petclinic` in three classes (HsqlJdbc, Jpa, SpringDataJpa), and the `OwnerRestControllerV1Tests` classes are `@SpringBootTest` too. A context reused or initialised without re-running schema and data can carry the leaked rows across classes. Currently each context's schema init appears to reset the data, but that has not been verified.

## Issues
### Critical (0)
None.

### Medium (1)
1. `src/test/java/org/springframework/samples/petclinic/service/clinicService/AbstractClinicServiceTests.java:~131-176` (the two non-transactional email tests) — committed rows "Emailtest" and "Emailupdate" are never removed. They make `shouldFindOwnersPage` (`totalElements == 10`) order-dependent and can cause cross-class leakage on the shared in-memory HSQLDB. Fix, either one:
   - Add an `@AfterEach` that runs `jdbcTemplate.update("DELETE FROM owners WHERE last_name IN ('Emailtest','Emailupdate')")`. Pets and visits are not created, so there are no FK issues.
   - Make the tests `@Transactional` and flush before `emailInDb`. For JPA, call `entityManager.flush()` inside a new `flushCache()` hook beside `clearCache()`. `JdbcTemplate` joins the same transaction and connection under `JpaTransactionManager`, so the read still bypasses the persistence-context cache.

   The cleanup option is simpler and keeps the real commit path under test.

### Low (3)
1. `AbstractClinicServiceTests.java:21` — `JdbcTemplate` import is placed between the `springframework.data` imports. Move it next to the other `springframework` imports.
2. `OwnerRestControllerV1Tests.java` (new email block) — fully qualified `org.springframework.test.web.servlet.ResultMatcher` and `org.assertj.core.api.Assertions`. Most tests do not use the `performPost` helper. Fix: add imports and use the helper (or drop it).
3. `OwnerRestControllerV1Tests.java` (PUT-then-GET tests) — `clinicService` is mocked, so the GET after PUT reads the mutated mock object. It proves the controller copies the email, not persistence. Persistence is proven by `AbstractClinicServiceTests`. State this limitation in the verification report. NFR4 coverage is still unverified until Verification runs `pre-pr.sh --checks-only`.

## Summary
Both previous findings (Medium cache masking and Low 1 boundaries) are resolved, and no Critical findings remain. One new Medium: the intentionally non-transactional email tests leave committed rows that can break `shouldFindOwnersPage` (and could leak across contexts) if test order changes. Add an `@AfterEach` cleanup to fix it.

Status: REQUIRES FIXES (Medium 1). It becomes APPROVED once the cleanup is added.

## Deferrals
- **Medium 1 (non-transactional email tests leave rows 'Emailtest'/'Emailupdate')** — DEFERRED at the Step 6 gate by the user (option B). No reason was stated at the gate. State at deferral: all four `ClinicService*Tests` classes pass (39/39 each); the risk is that `shouldFindOwnersPage` (`totalElements == 10`) becomes order-dependent if test order changes. Recommended follow-up: `@AfterEach` cleanup in `AbstractClinicServiceTests`. Also carried forward: Lows 1-3 (Low 3 to be noted in the verification report).
