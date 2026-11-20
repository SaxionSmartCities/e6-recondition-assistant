package nl.saxion.e6.reconditioner.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.enterprise.inject.se.SeContainer;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import nl.saxion.e6.reconditioner.auth.KeycloakTokenService;
import nl.saxion.e6.reconditioner.client.ApiClientProducer;
import org.junit.jupiter.api.Test;

class ReconditionerWorkerCdiTest {

  @Test
  void injectsKeycloakConfigurationIntoService() {
    String previousUrl = System.getProperty("keycloak.auth-server-url");
    String previousRealm = System.getProperty("keycloak.realm");
    try {
      System.setProperty("keycloak.auth-server-url", "https://identity.example");
      System.setProperty("keycloak.realm", "test-realm");
      try (SeContainer container =
          SeContainerInitializer.newInstance()
              .addPackages(true, ReconditionerWorker.class, ApiClientProducer.class,
                  KeycloakTokenService.class)
              .initialize()) {
        assertEquals(
            "https://identity.example/realms/test-realm/protocol/openid-connect/token",
            container.select(KeycloakTokenService.class).get().buildTokenEndpoint());
      }
    } finally {
      restoreProperty("keycloak.auth-server-url", previousUrl);
      restoreProperty("keycloak.realm", previousRealm);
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
                KeycloakTokenService.class)
            .initialize()) {
      assertNotNull(container);
      assertTrue(container.isRunning());

      ReconditionerActivities activities =
          container.select(ReconditionerActivitiesImpl.class).get();
      assertNotNull(activities);
    }
  }
}
