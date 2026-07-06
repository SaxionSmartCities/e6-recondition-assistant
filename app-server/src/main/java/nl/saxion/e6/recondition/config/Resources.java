package nl.saxion.e6.recondition.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.spi.InjectionPoint;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** This class uses CDI to alias Java EE resources, such as the persistence context, to CDI beans */
// @Priority(Interceptor.Priority.LIBRARY_BEFORE + 10)
@ApplicationScoped
public class Resources {
  private static final ValidatorFactory validatorFactory =
      Validation.buildDefaultValidatorFactory();

  @Produces
  @PersistenceContext(unitName = "pu-ra")
  private EntityManager em;

  @Default
  @Produces
  public Logger produceLog(InjectionPoint injectionPoint) {
    return LoggerFactory.getLogger(injectionPoint.getMember().getDeclaringClass().getName());
  }

  @Default
  @Produces
  public Validator produceValidator() {
    return validatorFactory.getValidator();
  }

  @Default
  @Produces
  public ObjectMapper produceObjectMapper() {
    ObjectMapper mapper = new ObjectMapper();
    mapper.registerModule(new JavaTimeModule());
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    mapper.setDefaultPropertyInclusion(JsonInclude.Include.NON_EMPTY);
    // When the following statement is enabled, the complete Page object is omitted in case of an
    // empty response.
    // That is undesirable.
    // Some other values seen at the generation of a client
    //		mapper.setSerializationInclusion(JsonInclude.Include.NON_DEFAULT);
    //	    mapper.disable(DeserializationFeature.FAIL_ON_INVALID_SUBTYPE);
    //	    mapper.enable(SerializationFeature.WRITE_ENUMS_USING_TO_STRING);
    //	    mapper.enable(DeserializationFeature.READ_ENUMS_USING_TO_STRING);
    //	    mapper.setDateFormat(new RFC3339DateFormat());
    return mapper;
  }
}
