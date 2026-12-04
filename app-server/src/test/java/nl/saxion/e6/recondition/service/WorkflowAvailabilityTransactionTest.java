package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.arjuna.ats.jta.TransactionManager;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import jakarta.transaction.Status;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationSet;
import nl.saxion.e6.recondition.domain.entity.ConfigurationVersion;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.OrganizationDao;
import org.jboss.weld.environment.se.Weld;
import org.junit.jupiter.api.Test;

class WorkflowAvailabilityTransactionTest {
  @ApplicationScoped
  public static class Dependencies {
    @Produces static DeviceService devices = mock(DeviceService.class);
    @Produces static OrganizationDao organizations = mock(OrganizationDao.class);
    @Produces static ConfigurationVersionDao versions = mock(ConfigurationVersionDao.class);
    @Produces static ConfigurationPayloadDao payloads = mock(ConfigurationPayloadDao.class);
    @Produces static ConfigurationAuthorization authorization = mock(ConfigurationAuthorization.class);
    @Produces static ObjectMapper mapper = new ObjectMapper();
  }

  // Weld SE has no container JTA interceptor; model REQUIRED/REQUIRES_NEW with Narayana.
  @Interceptor
  @Transactional
  @Priority(Interceptor.Priority.PLATFORM_BEFORE + 200)
  public static class TransactionInterceptor {
    @AroundInvoke
    public Object invoke(InvocationContext context) throws Exception {
      var manager = TransactionManager.transactionManager();
      var annotation = context.getMethod().getAnnotation(Transactional.class);
      var suspended = annotation.value() == Transactional.TxType.REQUIRES_NEW ? manager.suspend() : null;
      boolean owner = manager.getTransaction() == null;
      if (owner) manager.begin();
      try {
        Object result = context.proceed();
        if (owner) manager.commit();
        return result;
      } catch (Exception e) {
        if (owner) manager.rollback();
        else if (e instanceof RuntimeException) manager.setRollbackOnly();
        throw e;
      } finally {
        if (suspended != null) manager.resume(suspended);
      }
    }
  }

  @Interceptor
  @Transactional(Transactional.TxType.REQUIRES_NEW)
  @Priority(Interceptor.Priority.PLATFORM_BEFORE + 201)
  public static class NewTransactionInterceptor extends TransactionInterceptor {}

  @Test
  void invalidResolverDoesNotMarkCallerTransactionRollbackOnly() throws Exception {
    try (var container = new Weld().disableDiscovery().addBeanClasses(Dependencies.class,
        WorkflowAvailabilityChecker.class, WorkflowSnapshotResolver.class, TransactionInterceptor.class,
        NewTransactionInterceptor.class).initialize()) {
      var type = new DeviceType();
      var org = new Organization();
      when(Dependencies.devices.findDeviceType(1L)).thenReturn(Optional.of(type));
      when(Dependencies.organizations.find(1L)).thenReturn(Optional.of(org));
      var version = new ConfigurationVersion();
      version.setConfigurationSet(new ConfigurationSet());
      when(Dependencies.versions.findPublished(type, null, ConfigSetScopeType.GLOBAL)).thenReturn(List.of(version));
      var resolver = container.select(WorkflowAvailabilityChecker.class).get();
      var manager = TransactionManager.transactionManager();
      manager.begin();
      try {
        var outer = manager.getTransaction();
        assertThrows(IllegalArgumentException.class, () -> resolver.available(1L, 1L));
        assertSame(outer, manager.getTransaction());
        assertEquals(Status.STATUS_ACTIVE, manager.getStatus());
        manager.commit();
      } finally {
        if (manager.getTransaction() != null) manager.rollback();
      }
      verify(Dependencies.payloads, never()).insertIfAbsent(any(), any(), any());
    }
  }
}