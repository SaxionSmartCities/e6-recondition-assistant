package nl.saxion.e6.recondition.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {PeriodValidator.class})
@Documented
public @interface ValidPeriod {

  String message() default "{untilAfterSince.validation.message}";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
