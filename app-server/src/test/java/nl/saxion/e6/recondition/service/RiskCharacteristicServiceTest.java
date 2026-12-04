package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.Persistence;
import jakarta.transaction.TransactionalException;
import jakarta.ws.rs.WebApplicationException;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDeviceTypeDao;
import nl.saxion.e6.recondition.jaxrs.TransactionalExceptionMapper;
import org.junit.jupiter.api.Test;

class RiskCharacteristicServiceTest {
    @Test
    void publishedHistoryBlocksUpdateAndDeleteAfterGateAndRiskLock() throws Exception {
        var risks = mock(RiskCharacteristicDao.class);
        var versions = mock(ConfigurationVersionDao.class);
        var risk = new nl.saxion.e6.recondition.domain.entity.RiskCharacteristic();
        risk.setCode("RISK");
        risk.setCharacteristic("Original");
        when(risks.findForUpdate(1L)).thenReturn(java.util.Optional.of(risk));
        when(risks.isReferencedByPublishedHistory(1L)).thenReturn(true);
        var service = new RiskCharacteristicService();
        inject(service, "risks", risks);
        inject(service, "versions", versions);
        assertStatus(409, () -> service.update(1L, "RISK", "Changed", null, null));
        assertEquals("Original", risk.getCharacteristic());
        var order = inOrder(versions, risks);
        order.verify(versions).lockPublicationGate();
        order.verify(risks).findForUpdate(1L);
        order.verify(risks).isReferencedByPublishedHistory(1L);
        assertStatus(409, () -> service.delete(1L));
        order.verify(versions).lockPublicationGate();
        order.verify(risks).findForUpdate(1L);
        order.verify(risks).isReferencedByPublishedHistory(1L);
        verify(risks, never()).remove(any());
    }
    @Test
    void concurrentCreatesCannotBothUseTheSameCode() throws Exception {
        var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
                "jakarta.persistence.jdbc.url", "jdbc:h2:mem:risk_concurrent;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
                "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"));
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> create = () -> {
                var em = factory.createEntityManager();
                try {
                    var risks = new RiskCharacteristicDao();
                    inject(risks, "em", em);
                    var service = new RiskCharacteristicService();
                    inject(service, "risks", risks);
                    em.getTransaction().begin();
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out");
                    }
                    service.create("RACE", "Concurrent", null, null);
                    em.getTransaction().commit();
                    return 201;
                } catch (WebApplicationException e) {
                    if (em.getTransaction().isActive()) {
                        em.getTransaction().rollback();
                    }
                    return e.getResponse().getStatus();
                } finally {
                    if (em.getTransaction().isActive()) {
                        em.getTransaction().rollback();
                    }
                    em.close();
                }
            };
            var first = executor.submit(create);
            var second = executor.submit(create);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(List.of(201, 409), java.util.stream.Stream.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)).sorted().toList());
        } finally {
            start.countDown();
            factory.close();
        }
    }

    @Test
    void mapsActualDuplicateCodeAtFlush() throws Exception {
        var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
                "jakarta.persistence.jdbc.url", "jdbc:h2:mem:risk_conflict;DB_CLOSE_DELAY=-1",
                "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"));
        var em = factory.createEntityManager();
        try {
            var risks = new RiskCharacteristicDao();
            inject(risks, "em", em);
            var service = new RiskCharacteristicService();
            inject(service, "risks", risks);
            em.getTransaction().begin();
            service.create("DUPLICATE", "First", null, null);
            em.getTransaction().commit();
            em.getTransaction().begin();
            assertStatus(409, () -> service.create("DUPLICATE", "Second", null, null));
            em.getTransaction().rollback();
        } finally {
            em.close();
            factory.close();
        }
    }

    @Test
    void mapsWrappedCommitConflictsAndDoesNotMisclassifyOtherErrors() {
        var mapper = new TransactionalExceptionMapper();
        for (String state : List.of("23505", "23503")) {
            var wrapped = new TransactionalException("commit", new RuntimeException(new SQLException("sensitive", state)));
            var response = mapper.toResponse(wrapped);
            assertEquals(409, response.getStatus());
            assertFalse(response.getEntity().toString().contains("sensitive"));
        }
        assertEquals(500, mapper.toResponse(new TransactionalException("commit", new SQLException("failure", "08006"))).getStatus());
        assertEquals(404, mapper.toResponse(new TransactionalException("wrapped", new RuntimeException(new jakarta.ws.rs.NotFoundException()))).getStatus());
        SQLException first = new SQLException("outer", "HY000");
        first.setNextException(new SQLException("duplicate", "23505"));
        assertTrue(RiskCharacteristicService.isDatabaseConflict(first));
    }

    @Test
    void managesCatalogueAssociationsAndEffectiveRisks() throws Exception {
        var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
                "jakarta.persistence.jdbc.url", "jdbc:h2:mem:risk_service;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"));
        var em = factory.createEntityManager();
        try {
            var risks = new RiskCharacteristicDao();
            var overrides = new RiskCharacteristicDeviceTypeDao();
            var families = new DeviceFamilyDao();
            var types = new DeviceTypeDao();
            var versions = new ConfigurationVersionDao();
            for (var dao : List.of(risks, overrides, families, types, versions)) {
                inject(dao, "em", em);
            }
            var service = new RiskCharacteristicService();
            inject(service, "risks", risks);
            inject(service, "overrides", overrides);
            inject(service, "families", families);
            inject(service, "types", types);
            inject(service, "versions", versions);
            em.getTransaction().begin();
            em.createNativeQuery("create table configuration_publication_gate (id integer primary key)").executeUpdate();
            em.createNativeQuery("insert into configuration_publication_gate (id) values (1)").executeUpdate();
            var family = new DeviceFamily(1);
            family.setDisplayName("Appliance");
            family.setCategoryEu6("category");
            family.setCategoryEu10("category");
            em.persist(family);
            var type = new DeviceType();
            type.setDisplayName("Washer");
            type.setDeviceFamily(family);
            em.persist(type);
            var battery = service.create("BATTERY", "Battery", null, null);
            var heat = service.create("HEAT", "Heating", "Burns", null);
            var extra = service.create("EXTRA", "Extra", null, null);
            service.associateFamily(family.getId(), battery.id());
            service.associateFamily(family.getId(), battery.id());
            service.setOverride(type.getId(), battery.id(), RiskCharacteristicOverrideAction.EXCLUDE);
            service.setOverride(type.getId(), heat.id(), RiskCharacteristicOverrideAction.INCLUDE);
            em.getTransaction().commit();
            em.clear();

            em.getTransaction().begin();
            assertEquals(List.of("BATTERY", "EXTRA", "HEAT"), service.list().stream().map(RiskCharacteristicService.RiskData::code).toList());
            assertEquals(List.of("BATTERY"), service.listFamily(family.getId()).stream().map(RiskCharacteristicService.RiskData::code).toList());
            assertEquals(List.of("HEAT"), service.resolveEffective(type.getId()).stream().map(RiskCharacteristicService.RiskData::code).toList());
            assertEquals(2, service.listOverrides(type.getId()).size());
            assertStatus(409, () -> service.delete(battery.id()));
            assertStatus(409, () -> service.delete(heat.id()));
            service.removeOverride(type.getId(), battery.id());
            service.setOverride(type.getId(), heat.id(), RiskCharacteristicOverrideAction.EXCLUDE);
            assertEquals(List.of("BATTERY"), service.resolveEffective(type.getId()).stream().map(RiskCharacteristicService.RiskData::code).toList());
            service.disassociateFamily(family.getId(), battery.id());
            service.removeOverride(type.getId(), heat.id());
            service.update(extra.id(), "EXTRA", "Changed", null, "Example");
            assertStatus(400, () -> service.update(extra.id(), "DIFFERENT", "Changed", null, null));
            assertEquals("EXTRA", service.get(extra.id()).code());
            service.delete(battery.id());
            em.getTransaction().commit();
            em.clear();

            em.getTransaction().begin();
            assertEquals("Changed", service.get(extra.id()).characteristic());
            assertEquals(List.of(), service.resolveEffective(type.getId()));
            assertStatus(404, () -> service.get(battery.id()));
            assertStatus(404, () -> service.listFamily(999L));
            assertStatus(404, () -> service.listOverrides(999L));
            assertStatus(400, () -> service.get(null));
            assertStatus(400, () -> service.create("", "Invalid", null, null));
            assertStatus(400, () -> service.setOverride(type.getId(), heat.id(), null));
            em.getTransaction().commit();
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
            factory.close();
        }
    }

    private static void assertStatus(int status, org.junit.jupiter.api.function.Executable action) {
        assertEquals(status, assertThrows(WebApplicationException.class, action).getResponse().getStatus());
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}