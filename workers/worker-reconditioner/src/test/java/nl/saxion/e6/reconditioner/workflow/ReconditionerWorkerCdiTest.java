package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.enterprise.inject.se.SeContainer;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import nl.saxion.e6.reconditioner.auth.OAuthTokenService;
import nl.saxion.e6.reconditioner.client.ApiClientProducer;
import org.junit.jupiter.api.Test;

class ReconditionerWorkerCdiTest {

  @Test
  void injectsOAuthConfigurationIntoService() {
    String previousUrl = System.getProperty("oauth.auth-server-url");
    String previousRealm = System.getProperty("oauth.realm");
    try {
      System.setProperty("oauth.auth-server-url", "https://identity.example");
      System.setProperty("oauth.realm", "test-realm");
      try (SeContainer container =
          SeContainerInitializer.newInstance()
              .addPackages(true, ReconditionerWorker.class, ApiClientProducer.class,
                  OAuthTokenService.class)
              .initialize()) {
        assertEquals(
            "https://identity.example/realms/test-realm/protocol/openid-connect/token",
            container.select(OAuthTokenService.class).get().buildTokenEndpoint());
      }
    } finally {
      restoreProperty("oauth.auth-server-url", previousUrl);
      restoreProperty("oauth.realm", previousRealm);
    }
  }

  private static void restoreProperty(String key, String value) {
    if (value == null) {
      System.clearProperty(key);
    } else {
      System.setProperty(key, value);
    }
  }

  @Test
  void testCdiContainerBootstrapAndActivitiesResolution() {
    try (SeContainer container =
        SeContainerInitializer.newInstance()
            .addPackages(
                true,
                ReconditionerWorker.class,
                ApiClientProducer.class,
                OAuthTokenService.class)
            .initialize()) {
      assertNotNull(container);
      assertTrue(container.isRunning());

      ReconditionerActivities activities =
          container.select(ReconditionerActivitiesImpl.class).get();
      assertNotNull(activities);
    }
  }
}
