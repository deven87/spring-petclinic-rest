package org.springframework.samples.petclinic.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Set;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/**
 * @author Michael Isvy
 *         Simple test to make sure that Bean Validation is working
 *         (useful when upgrading to a new version of Hibernate Validator/ Bean Validation)
 */
class ValidatorTests {

    private Validator createValidator() {
        LocalValidatorFactoryBean localValidatorFactoryBean = new LocalValidatorFactoryBean();
        localValidatorFactoryBean.afterPropertiesSet();
        return localValidatorFactoryBean;
    }

    @Test
    void shouldNotValidateWhenFirstNameEmpty() {

        LocaleContextHolder.setLocale(Locale.ENGLISH);
        Person person = new Person();
        person.setFirstName("");
        person.setLastName("smith");

        Validator validator = createValidator();
        Set<ConstraintViolation<Person>> constraintViolations = validator.validate(person);

        assertThat(constraintViolations.size()).isEqualTo(1);
        ConstraintViolation<Person> violation = constraintViolations.iterator().next();
        assertThat(violation.getPropertyPath().toString()).isEqualTo("firstName");
        assertThat(violation.getMessage()).isEqualTo("must not be empty");
    }

    @Test
    void shouldNotValidateOwnerWithInvalidEmail() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        Owner owner = validOwner();
        owner.setEmail("not-an-email");

        Set<ConstraintViolation<Owner>> violations = createValidator().validate(owner);

        assertThat(violations).hasSize(1);
        ConstraintViolation<Owner> violation = violations.iterator().next();
        assertThat(violation.getPropertyPath().toString()).isEqualTo("email");
        assertThat(violation.getMessage()).isEqualTo("Email must be a valid email address");
    }

    @Test
    void shouldNotValidateOwnerWithEmailLongerThan254() {
        Owner owner = validOwner();
        owner.setEmail("a".repeat(250) + "@b.co");

        assertThat(createValidator().validate(owner)).isNotEmpty();
    }

    @Test
    void shouldValidateOwnerWithEmailOfExactly254Characters() {
        String email = "a".repeat(64) + "@" + "b".repeat(63) + "." + "b".repeat(63) + "." + "b".repeat(61);
        assertThat(email).hasSize(254);
        Owner owner = validOwner();
        owner.setEmail(email);

        assertThat(createValidator().validate(owner)).isEmpty();
    }

    @Test
    void shouldValidateOwnerWithValidOrNullEmail() {
        Owner owner = validOwner();
        owner.setEmail("john@example.com");
        assertThat(createValidator().validate(owner)).isEmpty();

        owner.setEmail(null);
        assertThat(createValidator().validate(owner)).isEmpty();
    }

    private Owner validOwner() {
        Owner owner = new Owner();
        owner.setFirstName("John");
        owner.setLastName("Smith");
        owner.setAddress("1 Main St");
        owner.setCity("Madison");
        owner.setTelephone("6085551023");
        return owner;
    }

}
