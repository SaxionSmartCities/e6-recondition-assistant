package nl.saxion.e6.reconditioner.client;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.v1.DeviceTypesApi;
import nl.saxion.e6.reconditioner.auth.BearerAuthFilter;
import nl.saxion.e6.reconditioner.auth.OAuthTokenService;
import org.eclipse.microprofile.config.ConfigProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CDI Producer for OpenAPI ApiClient and API instances with dynamic Bearer authentication.
 */
@ApplicationScoped
public class ApiClientProducer {

  private static final Logger logger = LoggerFactory.getLogger(ApiClientProducer.class);
  private static final String DEFAULT_APP_SERVER_URL = "http://localhost:8080/reconditioner/api/v1";

  @Produces
  @ApplicationScoped
  public ApiClient produceApiClient(OAuthTokenService tokenService) {
    String basePath = resolveConfig("APP_SERVER_URL", "app-server.url", DEFAULT_APP_SERVER_URL);
    logger.info("Initializing ApiClient with base path: {}", basePath);

    ApiClient apiClient = new ApiClient();
    apiClient.setBasePath(basePath);
    apiClient.getHttpClient().register(new BearerAuthFilter(tokenService));
    return apiClient;
  }

  @Produces
  @ApplicationScoped
  public DeviceTypesApi produceDeviceTypesApi(ApiClient apiClient) {
    return new DeviceTypesApi(apiClient);
  }

  private static String resolveConfig(String envKey, String propertyKey, String defaultValue) {
    String envVal = System.getenv(envKey);
    if (envVal != null && !envVal.isBlank()) {
      return envVal;
    }
    String sysVal = System.getProperty(propertyKey);
    if (sysVal != null && !sysVal.isBlank()) {
      return sysVal;
    }
    try {
      return ConfigProvider.getConfig()
          .getOptionalValue(propertyKey, String.class)
          .filter(val -> !val.isBlank())
          .orElse(defaultValue);
    } catch (Throwable ignored) {
      try (java.io.InputStream in = ApiClientProducer.class.getClassLoader()
          .getResourceAsStream("META-INF/microprofile-config.properties")) {
        if (in != null) {
          java.util.Properties props = new java.util.Properties();
          props.load(in);
          String propVal = props.getProperty(propertyKey);
          if (propVal != null && !propVal.isBlank()) {
            return propVal;
          }
        }
      } catch (Exception e) {
        // ignore fallback failure
      }
      return defaultValue;
    }
  }
}
