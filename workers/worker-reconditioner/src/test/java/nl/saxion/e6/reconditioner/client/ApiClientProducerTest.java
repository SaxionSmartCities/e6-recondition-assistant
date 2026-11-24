package nl.saxion.e6.reconditioner.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import nl.saxion.e6.recondition.api.ApiClient;
import nl.saxion.e6.recondition.api.v1.DeviceTypesApi;
import nl.saxion.e6.reconditioner.auth.OAuthTokenService;
import org.junit.jupiter.api.Test;

class ApiClientProducerTest {

  @Test
  void testProduceApiClientAndDeviceTypesApi() {
    ApiClientProducer producer = new ApiClientProducer();
    OAuthTokenService tokenService = mock(OAuthTokenService.class);

    ApiClient apiClient = producer.produceApiClient(tokenService);
    assertNotNull(apiClient);
    assertNotNull(apiClient.getBasePath());

    DeviceTypesApi deviceTypesApi = producer.produceDeviceTypesApi(apiClient);
    assertNotNull(deviceTypesApi);
    assertEquals(apiClient, deviceTypesApi.getApiClient());
  }
}
