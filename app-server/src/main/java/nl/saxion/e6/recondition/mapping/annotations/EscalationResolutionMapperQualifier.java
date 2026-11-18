package nl.saxion.e6.recondition.mapping.annotations;

import org.mapstruct.Qualifier;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.CLASS;

@Qualifier
@Retention(CLASS)
@Target({TYPE, METHOD})
public @interface EscalationResolutionMapperQualifier {}
