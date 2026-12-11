package vn.hrmpig.shared.devseed;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Seed steps call services directly, past the controllers' {@code @Valid}: they check each request
 * here, so demo data never holds what the API would refuse (TASK-050).
 */
public final class DevSeedValidation {

  private DevSeedValidation() {}

  /**
   * Returns {@code request} when it passes its Bean Validation rules.
   *
   * @param validator the application's validator
   * @param request a request record of the module's API
   * @param <T> the request type
   * @return the same request
   * @throws IllegalStateException naming the broken fields otherwise
   */
  public static <T> T valid(Validator validator, T request) {
    Set<ConstraintViolation<T>> violations = validator.validate(request);
    if (!violations.isEmpty()) {
      throw new IllegalStateException(
          "Invalid demo "
              + request.getClass().getSimpleName()
              + ": "
              + violations.stream()
                  .map(v -> v.getPropertyPath() + " " + v.getMessage())
                  .sorted()
                  .collect(Collectors.joining(", ")));
    }
    return request;
  }
}
