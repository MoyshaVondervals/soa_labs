package lab.worker.validation;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import javax.validation.ConstraintViolation;
import javax.validation.Validator;
import java.util.Comparator;
import java.util.List;
import lab.worker.dto.Violation;
import lab.worker.exception.ApiException;

@Component
public class BeanValidator {
  @Autowired private Validator validator;

  public BeanValidator() {}

  BeanValidator(Validator validator) {
    this.validator = validator;
  }

  public <T> T validate(T value) {
    List<Violation> violations =
        validator.validate(value).stream()
            .map(BeanValidator::toViolation)
            .sorted(Comparator.comparing(Violation::field))
            .toList();
    if (!violations.isEmpty()) throw ApiException.invalid(violations);
    return value;
  }

  private static Violation toViolation(ConstraintViolation<?> v) {
    return new Violation(v.getPropertyPath().toString(), v.getMessage());
  }
}
