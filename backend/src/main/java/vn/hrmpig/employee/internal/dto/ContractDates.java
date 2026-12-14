package vn.hrmpig.employee.internal.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** BR-06 on {@link ContractRequest}: the end date fits the kind; reported on {@code endDate}. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ContractDates.Validator.class)
public @interface ContractDates {

  /** Message of the violation. */
  String message() default
      "endDate is required and after startDate for probation and fixed-term contracts, and"
          + " absent for indefinite ones";

  /** Validation groups. */
  Class<?>[] groups() default {};

  /** Payload. */
  Class<? extends Payload>[] payload() default {};

  /** Checks the dates and points the error at {@code endDate}. */
  class Validator implements ConstraintValidator<ContractDates, ContractRequest> {

    @Override
    public boolean isValid(ContractRequest value, ConstraintValidatorContext context) {
      if (value == null || value.type() == null || value.startDate() == null) {
        return true;
      }
      boolean valid =
          value.type().hasTerm()
              ? value.endDate() != null && value.endDate().isAfter(value.startDate())
              : value.endDate() == null;
      if (valid) {
        return true;
      }
      context.disableDefaultConstraintViolation();
      context
          .buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
          .addPropertyNode("endDate")
          .addConstraintViolation();
      return false;
    }
  }
}
