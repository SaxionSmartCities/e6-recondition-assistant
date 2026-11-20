package nl.saxion.e6.reconditioner.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.v1.DefaultApi;
import nl.saxion.e6.reconditioner.auth.KeycloakTokenService;
import org.junit.jupiter.api.Test;

class ApiClientProducerTest {

  @Test
  void testProduceApiClientAndDefaultApi() {
    ApiClientProducer producer = new ApiClientProducer();
    KeycloakTokenService tokenService = mock(KeycloakTokenService.class);

    ApiClient apiClient = producer.produceApiClient(tokenService);
    assertNotNull(apiClient);
    assertNotNull(apiClient.getBasePath());

    DefaultApi defaultApi = producer.produceDefaultApi(apiClient);
    assertNotNull(defaultApi);
    assertEquals(apiClient, defaultApi.getApiClient());
  }
}
