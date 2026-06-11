package nl.saxion.e6.recondition.config;

import com.example.temporal.api.HttpsCallsResource;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;
import java.util.HashSet;
import java.util.Set;
import nl.saxion.e6.recondition.api.TestsResource;
import org.eclipse.microprofile.auth.LoginConfig;
import org.slf4j.Logger;

/**
 * A class extending {@link Application} and annotated with @ApplicationPath is the Java EE 8 "no
 * XML" approach to activating JAX-RS.
 *
 * <p>
 *
 * <p>Resources are served relative to the servlet path specified in the {@link ApplicationPath}
 * annotation.
 */
@ApplicationPath("/api")
@LoginConfig(authMethod = "MP-JWT")
@ApplicationScoped
public class RestApplication extends Application {
  @Inject private Logger log;

  @PostConstruct
  public void postConstruct() {
    StringBuilder builder = new StringBuilder();
    builder.append("\n------------------------------------------------");
    builder.append("\nStarting up Reconditioning Assistant");
    //        builder.append("\n\tVersion:  " + version.getVersionString());
    //        builder.append("\n\tBuilt On: " + version.getVersionDate());
    //        builder.append("\n\tBuild:    " + version.getCommitId());
    builder.append("\n------------------------------------------------");
    log.info(builder.toString());
  }

  /**
   * When an REST interface is defined through an API, the scanning does not work. Lists the classes
   * explicitly.
   */
  @Override
  public Set<Class<?>> getClasses() {
    Set<Class<?>> resources = new HashSet<>();
    resources.add(HttpsCallsResource.class);
    resources.add(TestsResource.class);
    //        resources.add(Jackson2ObjectMapperContextResolver.class);
    //        resources.add(OffsetDateTimeParamConverterProvider.class);
    //        resources.add(WebApplicationExceptionMapper.class);
    //        resources.add(EJBExceptionMapper.class);
    //        resources.add(SecurityExceptionMapper.class);
    //        resources.add(BusinessExceptionMapper.class);
    //        resources.add(ProcessingExceptionMapper.class);
    //        resources.add(JsonProcessingExceptionMapper.class);
    return resources;
  }
}
