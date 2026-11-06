package nl.saxion.e6.reconditioner.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Implementation of reconditioning activities using Jakarta REST Client and JSON mapping.
 */
@ApplicationScoped
public class ReconditionerActivitiesImpl implements ReconditionerActivities {

  private static final Logger logger = LoggerFactory.getLogger(ReconditionerActivitiesImpl.class);

  private final Client client;
  private final ObjectMapper objectMapper;
  private final String appServerBaseUrl;

  /**
   * Default constructor initializing default REST client and ObjectMapper.
   */
  public ReconditionerActivitiesImpl() {
    this(
        ClientBuilder.newClient(),
        new ObjectMapper(),
        System.getenv().getOrDefault("APP_SERVER_URL", "http://localhost:8080/reconditioner/api/v1"));
  }

  /**
   * Constructor with injected Client.
   *
   * @param client The Jakarta REST Client instance
   */
  @Inject
  public ReconditionerActivitiesImpl(Client client) {
    this(
        client,
        new ObjectMapper(),
        System.getenv().getOrDefault("APP_SERVER_URL", "http://localhost:8080/reconditioner/api/v1"));
  }

  /**
   * Full constructor for testing and custom configuration.
   *
   * @param client The REST client
   * @param objectMapper The Jackson object mapper
   * @param appServerBaseUrl Base URL of the app-server REST API
   */
  public ReconditionerActivitiesImpl(
      Client client, ObjectMapper objectMapper, String appServerBaseUrl) {
    this.client = client;
    this.objectMapper = objectMapper;
    this.appServerBaseUrl = appServerBaseUrl;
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

    String endpoint = String.format("%s/devices/%d/effective-configuration", appServerBaseUrl, deviceTypeId);

    try (Response response =
        client.target(endpoint).request(MediaType.APPLICATION_JSON_TYPE).get()) {
      if (response.getStatus() != 200) {
        String errorBody = response.readEntity(String.class);
        logger.error(
            "Failed to load effective configuration from {}: HTTP {} - {}",
            endpoint,
            response.getStatus(),
            errorBody);
        throw new IllegalStateException(
            "Failed to load effective configuration for deviceTypeId "
                + deviceTypeId
                + ": HTTP "
                + response.getStatus());
      }

      String json = response.readEntity(String.class);
      return parseWorkflowConfig(json);
    } catch (Exception e) {
      logger.error(
          "Error loading effective configuration for deviceTypeId {}: {}",
          deviceTypeId,
          e.getMessage());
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

  /**
   * Parses ConfigurationVersion JSON payload into structured WorkflowConfig.
   *
   * @param json JSON string of ConfigurationVersion
   * @return Structured WorkflowConfig
   */
  public WorkflowConfig parseWorkflowConfig(String json) {
    try {
      JsonNode root = objectMapper.readTree(json);

      Long versionId = root.hasNonNull("id") ? root.get("id").asLong() : 1L;
      int versionNumber = root.hasNonNull("versionNumber") ? root.get("versionNumber").asInt() : 1;
      String schemaVersion =
          root.hasNonNull("schemaVersion") ? root.get("schemaVersion").asText() : "1.0.0";

      List<WorkflowSectionConfig> sections = new ArrayList<>();
      JsonNode sectionsNode = root.get("configurationSections");

      if (sectionsNode != null && sectionsNode.isArray()) {
        for (JsonNode secNode : sectionsNode) {
          String sectionKey = "";
          String displayName = "";
          String ruleType = "";

          JsonNode defNode = secNode.get("sectionDefinition");
          if (defNode != null) {
            sectionKey = defNode.hasNonNull("sectionKey") ? defNode.get("sectionKey").asText() : "";
            displayName =
                defNode.hasNonNull("displayName") ? defNode.get("displayName").asText() : sectionKey;
            ruleType = defNode.hasNonNull("ruleType") ? defNode.get("ruleType").asText() : "";
          }

          boolean required =
              !secNode.hasNonNull("required") || secNode.get("required").asBoolean(true);
          int sortOrder = secNode.hasNonNull("sortOrder") ? secNode.get("sortOrder").asInt() : 0;

          List<WorkflowRuleConfig> rules = new ArrayList<>();
          JsonNode rulesNode = secNode.get("rules");
          if (rulesNode != null && rulesNode.isArray()) {
            for (JsonNode rNode : rulesNode) {
              String ruleKey = rNode.hasNonNull("ruleKey") ? rNode.get("ruleKey").asText() : "";
              String rType = rNode.hasNonNull("ruleType") ? rNode.get("ruleType").asText() : ruleType;
              String rDisplayName =
                  rNode.hasNonNull("displayName") ? rNode.get("displayName").asText() : ruleKey;
              String rDescription =
                  rNode.hasNonNull("description") ? rNode.get("description").asText() : "";

              Map<String, Object> metadata = new HashMap<>();
              JsonNode metaNode = rNode.get("metadata");
              if (metaNode != null && metaNode.isObject()) {
                Iterator<Map.Entry<String, JsonNode>> fields = metaNode.fields();
                while (fields.hasNext()) {
                  Map.Entry<String, JsonNode> field = fields.next();
                  metadata.put(
                      field.getKey(),
                      objectMapper.treeToValue(field.getValue(), Object.class));
                }
              }

              rules.add(
                  new WorkflowRuleConfig(
                      ruleKey, rType, rDisplayName, rDescription, metadata));
            }
          }

          sections.add(
              new WorkflowSectionConfig(
                  sectionKey, displayName, ruleType, required, sortOrder, rules));
        }
      }

      sections.sort(Comparator.comparingInt(WorkflowSectionConfig::sortOrder));
      return new WorkflowConfig(versionId, versionNumber, schemaVersion, sections);
    } catch (Exception e) {
      logger.error("Error parsing configuration JSON: {}", e.getMessage(), e);
      throw new IllegalArgumentException("Invalid configuration JSON: " + e.getMessage(), e);
    }
  }
}
