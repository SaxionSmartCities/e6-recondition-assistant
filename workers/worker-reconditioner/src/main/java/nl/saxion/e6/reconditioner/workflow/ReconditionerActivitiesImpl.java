package nl.saxion.e6.reconditioner.workflow;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.temporal.activity.Activity;
import io.temporal.activity.ActivityInfo;
import io.temporal.failure.ApplicationFailure;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.ApiException;
import nl.saxion.e6.recondition.api.v1.ConfigurationPayloadsApi;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion;
import nl.saxion.e6.reconditioner.auth.OAuthTokenService;
import org.mapstruct.factory.Mappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Implementation of reconditioning activities using typed OpenAPI client and MapStruct mapping. */
@ApplicationScoped
public class ReconditionerActivitiesImpl implements ReconditionerActivities {

  private static final Logger logger = LoggerFactory.getLogger(ReconditionerActivitiesImpl.class);
  private static final ObjectMapper json = new ObjectMapper();

  private final ApiClient apiClient;
  private final WorkflowConfigMapper workflowConfigMapper;

  /** Default constructor initializing default API client and mapper. */
  public ReconditionerActivitiesImpl() {
    this(createApiClient(), Mappers.getMapper(WorkflowConfigMapper.class));
  }

  private static ApiClient createApiClient() {
    nl.saxion.e6.reconditioner.client.ApiClientProducer producer =
        new nl.saxion.e6.reconditioner.client.ApiClientProducer();
    OAuthTokenService tokenService = new OAuthTokenService();
    return producer.produceApiClient(tokenService);
  }

  /**
   * Constructor with injected API client and WorkflowConfigMapper.
   *
   * @param apiClient The authenticated OpenAPI client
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
      throw ApplicationFailure.newNonRetryableFailure(
          "Configuration payload ID must be positive", "InvalidConfiguration");
    }
    logger.info("Loading configuration snapshot {}", configurationPayloadId);
    try {
      ConfigurationVersion apiModel =
          new ConfigurationPayloadsApi(apiClient).getConfigurationPayload(configurationPayloadId);
      if (apiModel == null) {
        throw ApplicationFailure.newNonRetryableFailure(
            "Received null configuration snapshot " + configurationPayloadId,
            "MissingConfiguration");
      }
      try {
        return workflowConfigMapper.toWorkflowConfig(apiModel);
      } catch (IllegalArgumentException e) {
        throw ApplicationFailure.newNonRetryableFailure(
            "Invalid configuration snapshot " + configurationPayloadId + ": " + e.getMessage(),
            "InvalidConfiguration");
      }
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
    ActivityInfo info = Activity.getExecutionContext().getInfo();
    String identity =
        encodeIdentity(info.getWorkflowId())
            + "."
            + encodeIdentity(info.getRunId())
            + "."
            + encodeIdentity(info.getActivityId());
    try {
      String eventId =
          HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(identity.getBytes(StandardCharsets.UTF_8)));
      Map<String, Object> detail = new LinkedHashMap<>();
      detail.put("stepKey", stepKey);
      detail.put("detailsJson", detailsJson);
      Map<String, String> event =
          Map.of(
              "eventId",
              eventId,
              "eventType",
              actionType,
              "detail",
              json.writeValueAsString(detail));
      apiClient.invokeAPI(
          "/jobs/" + apiClient.escapeString(jobId) + "/audit-events",
          "POST",
          List.of(),
          event,
          new HashMap<>(),
          new HashMap<>(),
          new HashMap<>(),
          "application/json",
          "application/json",
          new String[] {"Bearer-only"},
          null);
    } catch (ApiException | JsonProcessingException | NoSuchAlgorithmException e) {
      throw new IllegalStateException("Failed to record audit event for job " + jobId, e);
    }
  }

  private static String encodeIdentity(String value) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(Objects.requireNonNull(value).getBytes(StandardCharsets.UTF_8));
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
