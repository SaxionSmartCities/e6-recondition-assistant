package nl.saxion.e6.recondition.resource.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.ClientErrorException;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationRuleRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationSetRead;
import nl.saxion.e6.recondition.api.v1.model.ConfigurationVersionRead;
import nl.saxion.e6.recondition.service.ConfigurationReadService;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConfigurationReadResourceTest {
  @Mock private ConfigurationReadService service;
  @Mock private ConfigurationWriteService writeService;
  @InjectMocks private ConfigurationSetsResource sets;
  @InjectMocks private ConfigurationVersionsResource versions;
  @InjectMocks private RulesResource rules;


  @Test
  void delegatesReadsWithoutChangingResults() {
    var setList = List.of(new ConfigurationSetRead());
    var versionList = List.of(new ConfigurationVersionRead());
    var version = new ConfigurationVersionRead();
    var ruleList = List.of(new ConfigurationRuleRead());
    when(service.listSets()).thenReturn(setList);
    when(service.listVersions(1L)).thenReturn(versionList);
    when(service.getVersion(2L)).thenReturn(version);
    when(service.listRules("ORGANIZATION", 3L, 4L, "SAFETY_GATE", true)).thenReturn(ruleList);

    assertSame(setList, sets.listConfigurationSets().getEntity());
    assertSame(versionList, sets.listConfigurationVersions(1L).getEntity());
    assertSame(version, versions.getConfigurationVersion(2L).getEntity());
    assertSame(ruleList, rules.listRules("ORGANIZATION", 3L, 4L, "SAFETY_GATE", true).getEntity());
    verify(service).listRules("ORGANIZATION", 3L, 4L, "SAFETY_GATE", true);
  }

  @Test
  void permitsOmittedFilters() {
    var result = List.<ConfigurationRuleRead>of();
    when(service.listRules(null, null, null, null, null)).thenReturn(result);
    assertSame(result, rules.listRules(null, null, null, null, null).getEntity());
  }

  @Test
  void rejectsInvalidInputsBeforeDelegation() {
    assertEquals(400, sets.listConfigurationVersions(0L).getStatus());
    assertEquals(400, versions.getConfigurationVersion(null).getStatus());
    assertEquals(400, rules.listRules("bad", null, null, null, null).getStatus());
    assertEquals(400, rules.listRules(null, 0L, null, null, null).getStatus());
    assertEquals(400, rules.listRules(null, null, -1L, null, null).getStatus());
    assertEquals(400, rules.listRules(null, null, null, "bad", null).getStatus());
    verifyNoInteractions(service);
  }

  @Test
  void propagatesAuthorizationAndNotFoundFailures() {
    when(service.listSets()).thenThrow(new ClientErrorException(403));
    when(service.listVersions(1L)).thenThrow(new ClientErrorException(404));
    when(service.getVersion(2L)).thenThrow(new ClientErrorException(403));
    when(service.listRules(null, null, null, null, null)).thenThrow(new ClientErrorException(403));
    assertEquals(403, assertThrows(ClientErrorException.class, () -> sets.listConfigurationSets()).getResponse().getStatus());
    assertEquals(404, assertThrows(ClientErrorException.class, () -> sets.listConfigurationVersions(1L)).getResponse().getStatus());
    assertEquals(403, assertThrows(ClientErrorException.class, () -> versions.getConfigurationVersion(2L)).getResponse().getStatus());
    assertEquals(403, assertThrows(ClientErrorException.class, () -> rules.listRules(null, null, null, null, null)).getResponse().getStatus());
  }

  @Test
  void deleteRuleValidatesIdAndDelegates() {
    assertEquals(400, rules.deleteRule(null).getStatus());
    assertEquals(400, rules.deleteRule(0L).getStatus());
    assertEquals(400, rules.deleteRule(-1L).getStatus());
    verifyNoInteractions(writeService);

    var response = rules.deleteRule(123L);
    assertEquals(204, response.getStatus());
    verify(writeService).deleteRule(123L);
  }
}