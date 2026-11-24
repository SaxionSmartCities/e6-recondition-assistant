package nl.saxion.e6.reconditioner.workflow;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.GenericType;
import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.Pair;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.reconditioner.auth.OAuthTokenService;
import org.mapstruct.factory.Mappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;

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
    public WorkflowConfig loadEffectiveConfiguration(Long deviceTypeId, Long organizationId) {
        if (deviceTypeId == null || deviceTypeId <= 0) {
            throw new IllegalArgumentException("Device type ID must be positive");
        }
        ArrayList<Pair> queryParams = new ArrayList<>();
        if (organizationId != null) {
            queryParams.add(new Pair("organizationId", organizationId.toString()));
        }

        logger.info("Loading effective configuration for device type {} organization {}", deviceTypeId, organizationId);

        try {
            ConfigurationVersion apiModel =
                    apiClient.invokeAPI(
                            "/deviceTypes/" + deviceTypeId + "/effective-configuration",
                            "GET",
                            queryParams,
                            null,
                            new HashMap<>(),
                            new HashMap<>(),
                            new HashMap<>(),
                            "application/json",
                            null,
                            new String[]{"Bearer-only"},
                            new GenericType<ConfigurationVersion>() {
                            });
            if (apiModel == null) {
                throw new IllegalStateException(
                        "Received null configuration for device type " + deviceTypeId);
            }
            return workflowConfigMapper.toWorkflowConfig(apiModel);
        } catch (ApiException e) {
            logger.error(
                    "Failed to load effective configuration for device type {}: HTTP {} - {}",
                    deviceTypeId,
                    e.getCode(),
                    e.getResponseBody());
            throw new RuntimeException("Error loading configuration: " + e.getMessage(), e);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            logger.error(
                    "Unexpected error loading effective configuration for device type {}: {}",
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
