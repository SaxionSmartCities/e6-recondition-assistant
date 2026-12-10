package nl.saxion.e6.recondition.config;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;
import nl.saxion.e6.recondition.api.RestResourceRoot;
import nl.saxion.e6.recondition.api.TestsResource;
import nl.saxion.e6.recondition.jaxrs.BusinessExceptionMapper;
import nl.saxion.e6.recondition.jaxrs.ErrorHandlerServlet;
import nl.saxion.e6.recondition.jaxrs.Jackson2ObjectMapperContextResolver;
import nl.saxion.e6.recondition.jaxrs.JsonProcessingExceptionMapper;
import nl.saxion.e6.recondition.jaxrs.LocalDateParamConverterProvider;
import nl.saxion.e6.recondition.jaxrs.OffsetDateTimeParamConverterProvider;
import nl.saxion.e6.recondition.jaxrs.ProcessingExceptionMapper;
import nl.saxion.e6.recondition.jaxrs.PublicFileServlet;
import nl.saxion.e6.recondition.jaxrs.SecurityExceptionMapper;
import nl.saxion.e6.recondition.jaxrs.TransactionalExceptionMapper;
import nl.saxion.e6.recondition.jaxrs.WebApplicationExceptionMapper;
import nl.saxion.e6.recondition.resource.v1.ConfigurationPayloadsResource;
import nl.saxion.e6.recondition.resource.v1.ConfigurationSetsResource;
import nl.saxion.e6.recondition.resource.v1.ConfigurationVersionsResource;
import nl.saxion.e6.recondition.resource.v1.DeviceFamiliesResource;
import nl.saxion.e6.recondition.resource.v1.DeviceTypesResource;
import nl.saxion.e6.recondition.resource.v1.JobAuditResource;
import nl.saxion.e6.recondition.resource.v1.JobEvidenceResource;
import nl.saxion.e6.recondition.resource.v1.OrganizationsResource;
import nl.saxion.e6.recondition.resource.v1.RiskCharacteristicsResource;
import nl.saxion.e6.recondition.resource.v1.RulesResource;
import nl.saxion.e6.recondition.resource.v1.StagedWorkflowEvidenceResource;
import nl.saxion.e6.recondition.resource.v1.UsersResource;
import nl.saxion.e6.recondition.resource.v1.WorkflowDashboardResource;
import nl.saxion.e6.recondition.resource.v1.WorkflowEvidenceAssociationsResource;
import nl.saxion.e6.recondition.resource.v1.WorkflowJobsResource;
import nl.saxion.e6.recondition.resource.v1.WorkflowPreviewSizeFilter;
import nl.saxion.e6.recondition.resource.v1.WorkflowPreviewsResource;
import nl.saxion.e6.recondition.security.SecurityIdentityFilter;
import org.eclipse.microprofile.auth.LoginConfig;
import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Set;

/**
 * A class extending {@link Application} and annotated with @ApplicationPath is the Jakarta approach
 * to activating JAX-RS.
 *
 * <p>Resources are served relative to the servlet path specified in the {@link ApplicationPath}
 * annotation.
 */
@ApplicationPath(RestResourceRoot.APPLICATION_PATH)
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
    resources.add(ConfigurationPayloadsResource.class);
    resources.add(ConfigurationSetsResource.class);
    resources.add(ConfigurationVersionsResource.class);
    resources.add(DeviceFamiliesResource.class);
    resources.add(DeviceTypesResource.class);
    resources.add(JobAuditResource.class);
    resources.add(JobEvidenceResource.class);
    resources.add(OrganizationsResource.class);
    resources.add(RiskCharacteristicsResource.class);
    resources.add(RulesResource.class);
    resources.add(StagedWorkflowEvidenceResource.class);
    resources.add(UsersResource.class);
    resources.add(WorkflowDashboardResource.class);
    resources.add(WorkflowJobsResource.class);
    resources.add(WorkflowEvidenceAssociationsResource.class);
    resources.add(WorkflowPreviewSizeFilter.class);
    resources.add(WorkflowPreviewsResource.class);

    resources.add(BusinessExceptionMapper.class);
    resources.add(ErrorHandlerServlet.class);
    resources.add(Jackson2ObjectMapperContextResolver.class);
    resources.add(JsonProcessingExceptionMapper.class);
    resources.add(LocalDateParamConverterProvider.class);
    resources.add(OffsetDateTimeParamConverterProvider.class);
    resources.add(ProcessingExceptionMapper.class);
    resources.add(PublicFileServlet.class);
    resources.add(SecurityExceptionMapper.class);
    resources.add(SecurityIdentityFilter.class);
    resources.add(TransactionalExceptionMapper.class);
    resources.add(WebApplicationExceptionMapper.class);

    // Test only
    resources.add(TestsResource.class);

    return resources;
  }
}
