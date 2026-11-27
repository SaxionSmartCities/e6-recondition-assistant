package nl.saxion.e6.reconditioner.workflow;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import io.temporal.failure.ApplicationFailure;
import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.v1.ConfigurationPayloadsApi;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.reconditioner.auth.OAuthTokenService;
import org.mapstruct.factory.Mappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * Implementation of reconditioning activities using typed OpenAPI client and MapStruct mapping.
 */
@ApplicationScoped
public class ReconditionerActivitiesImpl implements ReconditionerActivities {

    private static final Logger logger = LoggerFactory.getLogger(ReconditionerActivitiesImpl.class);

    private final ApiClient apiClient;
    private final WorkflowConfigMapper workflowConfigMapper;

    /**
     * Default constructor initializing default API client and mapper.
     */
    public ReconditionerActivitiesImpl() {
        this(createApiClient(), Mappers.getMapper(WorkflowConfigMapper.class));
    }

    private static ApiClient createApiClient() {
        nl.saxion.e6.reconditioner.client.ApiClientProducer producer =
                new nl.saxion.e6.reconditioner.client.ApiClientProducer();
        OAuthTokenService tokenService =
                new OAuthTokenService();
        return producer.produceApiClient(tokenService);
    }

    /**
     * Constructor with injected API client and WorkflowConfigMapper.
     *
     * @param apiClient            The authenticated OpenAPI client
     * @param workflowConfigMapper The WorkflowConfigMapper instance
     */
    @Inject
    public ReconditionerActivitiesImpl(
            ApiClient apiClient, WorkflowConfigMapper workflowConfigMapper) {
        this.apiClient = apiClient;
        this.workflowConfigMapper =
                workflowConfigMapper != null
                        ? workflowConfigMapper
                        : Mappers.getMapper(WorkflowConfigMapper.class);
    }

    @Override
    public WorkflowConfig loadConfigurationSnapshot(Long configurationPayloadId) {
        if (configurationPayloadId == null || configurationPayloadId <= 0) {
            throw new IllegalArgumentException("Configuration payload ID must be positive");
        }
        logger.info("Loading configuration snapshot {}", configurationPayloadId);
        try {
            ConfigurationVersion apiModel =
                    new ConfigurationPayloadsApi(apiClient).getConfigurationPayload(configurationPayloadId);
            if (apiModel == null) {
                throw ApplicationFailure.newNonRetryableFailure(
                        "Received null configuration snapshot " + configurationPayloadId, "MissingConfiguration");
            }
            return workflowConfigMapper.toWorkflowConfig(apiModel);
        } catch (ApiException e) {
            logger.error(
                    "Failed to load configuration snapshot {}: HTTP {} - {}",
                    configurationPayloadId,
                    e.getCode(),
                    e.getResponseBody());
            if (e.getCode() == 404) {
                throw ApplicationFailure.newNonRetryableFailure(
                        "Configuration snapshot not found: " + configurationPayloadId, "MissingConfiguration");
            }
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
