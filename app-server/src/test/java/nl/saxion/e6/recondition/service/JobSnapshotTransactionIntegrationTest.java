package nl.saxion.e6.recondition.service;

import com.arjuna.ats.jta.TransactionManager;
import jakarta.transaction.Synchronization;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.repository.DeviceDao;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import nl.saxion.e6.recondition.domain.workflow.StepAction;

import javax.sql.XAConnection;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

/**
 * Exercises snapshot transaction participation with Narayana and an enlisted XA database.
 * JobService is constructed directly, and database writes use test DAO doubles.
 */
class JobSnapshotTransactionIntegrationTest {
    private static final ConfigurationService configurations = mock(ConfigurationService.class);

    private final JdbcDataSource database = new JdbcDataSource();
    private final JobService jobs = new JobService();
    private final DeviceService devices = mock(DeviceService.class);
    private final SecurityIdentity identity = mock(SecurityIdentity.class);
    private final DeviceType device = mock(DeviceType.class);
    private final Organization organization = mock(Organization.class);
    private final DeviceDao deviceDao = mock(DeviceDao.class);
    private final JobDao jobDao = mock(JobDao.class);
    private final JobAuditService audit = mock(JobAuditService.class);
    private static final String VALID = """
        {"workflowConfig":{"configurationVersionId":1,"versionNumber":1,"schemaVersion":"1",
          "sourceVersionIds":[1],"sections":[{"sectionKey":"inspection","displayName":"Inspection",
          "ruleType":"INSPECTION_POINT","rules":[{"ruleKey":"check","ruleType":"INSPECTION_POINT",
          "displayName":"Check","description":"","riskAction":null,"fixable":null,"correctiveAction":null,"photoRequired":null}]}]},
         "sourceConfigurations":[{"versionId":1,"versionNumber":1,"setId":2,"displayName":"Base","scope":"GLOBAL"}]}
        """;

    @Test
    void startAndConfigurationServiceUseRequiredTransactions() throws Exception {
        var transaction = JobService.class.getMethod("startJob", Long.class, String.class, Long.class)
                .getAnnotation(jakarta.transaction.Transactional.class);
        assertEquals(jakarta.transaction.Transactional.TxType.REQUIRED, transaction.value());
        assertTrue(java.util.Arrays.asList(transaction.rollbackOn()).contains(Exception.class));
        assertEquals(jakarta.transaction.Transactional.TxType.REQUIRED,
                ConfigurationService.class.getAnnotation(jakarta.transaction.Transactional.class).value());
    }

    @BeforeEach
    void setUp() throws Exception {
        reset(configurations);
        database.setURL("jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        try (Connection connection = database.getConnection(); var statement = connection.createStatement()) {
            statement.execute("create table snapshot (id bigint primary key, payload varchar(100))");
            statement.execute("create table persisted_job (id varchar(36) primary key, snapshot_id bigint not null)");
        }
        setField("logger", mock(Logger.class));
        setField("deviceService", devices);
        setField("securityIdentity", identity);
        setField("devices", deviceDao);
        setField("jobs", jobDao);
        setField("audit", audit);
        setField("configurationService", configurations);
        var user = mock(User.class);
        var authorization = mock(JobAuthorization.class);
        when(authorization.access(false)).thenReturn(user);
        when(authorization.startOrganization(user, null)).thenReturn(organization);
        setField("authorization", authorization);
        var family = mock(DeviceFamily.class);
        when(devices.findDeviceType(1L)).thenReturn(Optional.of(device));
        when(identity.getRealUser()).thenReturn(user);
        when(user.getId()).thenReturn(3L);
        when(user.getOrganization()).thenReturn(organization);
        when(organization.getId()).thenReturn(4L);
        when(device.getDeviceFamily()).thenReturn(family);
        when(family.getId()).thenReturn(2L);
        var registered = mock(Device.class);
        when(registered.getId()).thenReturn(7L);
        when(deviceDao.register(4L, "serial", 1L)).thenReturn(registered);
        when(jobDao.save(any())).thenAnswer(invocation -> {
            Job job = invocation.getArgument(0);
            try (var statement = enlistedConnection().prepareStatement("insert into persisted_job values (?, ?)")) {
                statement.setString(1, job.getId().toString());
                statement.setLong(2, job.getConfigurationPayloadId());
                statement.executeUpdate();
            }
            return job;
        });
    }

    private void setField(String name, Object value) throws Exception {
        Field field = JobService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(jobs, value);
    }

    private Connection enlistedConnection() throws Exception {
        XAConnection xa = database.getXAConnection();
        Connection connection = xa.getConnection();
        var tx = TransactionManager.transactionManager().getTransaction();
        assertNotNull(tx, "write must run in a JTA transaction");
        assertTrue(tx.enlistResource(xa.getXAResource()));
        tx.registerSynchronization(new Synchronization() {
            public void beforeCompletion() {
            }

            public void afterCompletion(int status) {
                try {
                    connection.close();
                    xa.close();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        });
        return connection;
    }

    private void insertSnapshot() throws Exception {
        Connection connection = enlistedConnection();
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("insert into snapshot values (5, 'configuration')");
        }
    }

    private boolean snapshotVisible(long id) throws Exception {
        try (Connection connection = database.getConnection();
             var statement = connection.prepareStatement("select payload from snapshot where id = ?")) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next() && "configuration".equals(rows.getString(1));
            }
        }
    }

    @Test
    void snapshotAndJobCommitTogether() throws Exception {
        var manager = TransactionManager.transactionManager();
        manager.begin();
        var outer = manager.getTransaction();
        when(configurations.getEffectiveConfigurationPayload(device, organization)).thenAnswer(invocation -> {
            assertSame(outer, manager.getTransaction());
            insertSnapshot();
            var payload = new ConfigurationPayload();
            payload.setId(5L);
            payload.setPayload(VALID);
            return payload;
        });
        StepAction action;
        try {
            action = jobs.startJob(1L, "serial", null);
            assertSame(outer, manager.getTransaction());
            assertFalse(snapshotVisible(5L));
            try (Connection connection = database.getConnection(); var statement = connection.createStatement();
                 var rows = statement.executeQuery("select count(*) from persisted_job")) {
                rows.next();
                assertEquals(0, rows.getInt(1));
            }
            manager.commit();
        } finally {
            if (manager.getTransaction() != null) {
                manager.rollback();
            }
        }
        assertTrue(snapshotVisible(5L));
        try (Connection connection = database.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("select id, snapshot_id from persisted_job")) {
            assertTrue(rows.next());
            assertEquals(action.jobId(), rows.getString(1));
            assertEquals(5L, rows.getLong(2));
            assertFalse(rows.next());
        }
    }

    @Test
    void snapshotFailureRollsBackAndPreventsWorkflowStart() throws Exception {
        when(configurations.getEffectiveConfigurationPayload(device, organization)).thenAnswer(invocation -> {
            insertSnapshot();
            throw new NotFoundException("snapshot failed");
        });
        var manager = TransactionManager.transactionManager();
        manager.begin();
        var outer = manager.getTransaction();
        try {
            assertThrows(NotFoundException.class, () -> jobs.startJob(1L, "serial", null));
            assertSame(outer, manager.getTransaction());
            assertFalse(snapshotVisible(5L));
        } finally {
            manager.rollback();
        }
        assertFalse(snapshotVisible(5L));
    }

    @Test
    void callerRollbackAfterAuditFailureRemovesSnapshotAndJob() throws Exception {
        var manager = TransactionManager.transactionManager();
        manager.begin();
        var outer = manager.getTransaction();
        when(configurations.getEffectiveConfigurationPayload(device, organization)).thenAnswer(invocation -> {
            assertSame(outer, manager.getTransaction());
            insertSnapshot();
            var payload = new ConfigurationPayload();
            payload.setId(5L);
            payload.setPayload(VALID);
            return payload;
        });
        doThrow(new IllegalStateException("audit failed")).when(audit).appendHuman(any(), any(), any(), any());
        try {
            assertThrows(IllegalStateException.class, () -> jobs.startJob(1L, "serial", null));
            assertSame(outer, manager.getTransaction());
            assertFalse(snapshotVisible(5L));
        } finally {
            manager.rollback();
        }
        assertFalse(snapshotVisible(5L));
        try (Connection connection = database.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("select count(*) from persisted_job")) {
            rows.next();
            assertEquals(0, rows.getInt(1));
        }
    }
}