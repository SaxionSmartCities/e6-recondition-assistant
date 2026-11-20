package nl.saxion.e6.reconditioner.workflow;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.v1.DefaultApi;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import org.mapstruct.factory.Mappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Implementation of reconditioning activities using typed OpenAPI client and MapStruct mapping.
 */
@ApplicationScoped
public class ReconditionerActivitiesImpl implements ReconditionerActivities {

  private static final Logger logger = LoggerFactory.getLogger(ReconditionerActivitiesImpl.class);

  private final DefaultApi defaultApi;
  private final WorkflowConfigMapper workflowConfigMapper;

  /**
   * Default constructor initializing default API client and mapper.
   */
  public ReconditionerActivitiesImpl() {
    this(createDefaultApi(), Mappers.getMapper(WorkflowConfigMapper.class));
  }

  private static DefaultApi createDefaultApi() {
    nl.saxion.e6.reconditioner.client.ApiClientProducer producer =
        new nl.saxion.e6.reconditioner.client.ApiClientProducer();
    nl.saxion.e6.reconditioner.auth.KeycloakTokenService tokenService =
        new nl.saxion.e6.reconditioner.auth.KeycloakTokenService();
    nl.saxion.e6.recondition.api.ApiClient apiClient = producer.produceApiClient(tokenService);
    return new DefaultApi(apiClient);
  }

  /**
   * Constructor with injected DefaultApi and WorkflowConfigMapper.
   *
   * @param defaultApi The OpenAPI DefaultApi instance
   * @param workflowConfigMapper The WorkflowConfigMapper instance
   */
  @Inject
  public ReconditionerActivitiesImpl(
      DefaultApi defaultApi, WorkflowConfigMapper workflowConfigMapper) {
    this.defaultApi = defaultApi;
    this.workflowConfigMapper =
        workflowConfigMapper != null
            ? workflowConfigMapper
            : Mappers.getMapper(WorkflowConfigMapper.class);
  }

  @Override
  public WorkflowConfig loadEffectiveConfiguration(Long deviceTypeId, Long organizationId) {
    logger.info(
        "Loading effective configuration for deviceTypeId: {}, organizationId: {}",
        deviceTypeId,
        organizationId);

    if (deviceTypeId == null) {
      throw new IllegalArgumentException("deviceTypeId must not be null");
    }

    try {
      ConfigurationVersion apiModel = defaultApi.getEffectiveConfiguration(deviceTypeId);
      if (apiModel == null) {
        throw new IllegalStateException(
            "Received null configuration for deviceTypeId " + deviceTypeId);
      }
      return workflowConfigMapper.toWorkflowConfig(apiModel);
    } catch (ApiException e) {
      logger.error(
          "Failed to load effective configuration for deviceTypeId {}: HTTP {} - {}",
          deviceTypeId,
          e.getCode(),
          e.getResponseBody());
      throw new RuntimeException("Error loading configuration: " + e.getMessage(), e);
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw e;
    } catch (Exception e) {
      logger.error(
          "Unexpected error loading effective configuration for deviceTypeId {}: {}",
          deviceTypeId,
          e.getMessage(),
          e);
      throw new RuntimeException("Error loading configuration: " + e.getMessage(), e);
    }
  }

  @Override
  public void recordAuditTrail(
      String jobId, String stepKey, String actionType, Long userId, String detailsJson) {
    logger.info(
        "AUDIT: jobId={}, stepKey={}, actionType={}, userId={}, details={}",
        jobId,
        stepKey,
        actionType,
        userId,
        detailsJson);
  }

  @Override
  public void storeMediaAssetReference(
      String jobId, String stepKey, String assetUri, String mediaType) {
    logger.info(
        "STORE ASSET: jobId={}, stepKey={}, assetUri={}, mediaType={}",
        jobId,
        stepKey,
        assetUri,
        mediaType);
  }
}
