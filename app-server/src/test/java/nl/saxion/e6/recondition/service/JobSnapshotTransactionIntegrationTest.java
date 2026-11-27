package nl.saxion.e6.recondition.service;

import com.arjuna.ats.jta.TransactionManager;
import com.arjuna.ats.jta.cdi.TransactionExtension;
import com.arjuna.ats.jta.cdi.transactional.TransactionalInterceptorRequiresNew;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.workflow.Functions;
import jakarta.enterprise.inject.Produces;
import jakarta.transaction.Synchronization;
import nl.saxion.e6.recondition.domain.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.DeviceFamily;
import nl.saxion.e6.recondition.domain.DeviceType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.exceptions.CreateException;
import nl.saxion.e6.recondition.exceptions.NotFoundException;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflow;
import nl.saxion.e6.reconditioner.workflow.ReconditionerWorkflowInput;
import org.h2.jdbcx.JdbcDataSource;
import org.jboss.weld.junit5.WeldInitiator;
import org.jboss.weld.junit5.WeldJunit5Extension;
import org.jboss.weld.junit5.WeldSetup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;
import org.slf4j.Logger;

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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Exercises the production CDI transaction boundary with Narayana and an enlisted XA database.
 */
@ExtendWith(WeldJunit5Extension.class)
class JobSnapshotTransactionIntegrationTest {
    private static final ConfigurationService configurations = mock(ConfigurationService.class);

    public static class TestBeans {
        @Produces
        ConfigurationService configurationService() {
            return configurations;
        }
    }

    @WeldSetup
    public WeldInitiator weld = WeldInitiator.from(WeldInitiator.createWeld().addExtension(new TransactionExtension()).addBeanClasses(JobConfigurationSnapshotService.class, TestBeans.class, TransactionalInterceptorRequiresNew.class)).build();

    private final JdbcDataSource database = new JdbcDataSource();
    private final JobService jobs = new JobService();
    private final WorkflowClient client = mock(WorkflowClient.class);
    private final DeviceService devices = mock(DeviceService.class);
    private final SecurityIdentity identity = mock(SecurityIdentity.class);
    private final DeviceType device = mock(DeviceType.class);
    private final Organization organization = mock(Organization.class);

    @BeforeEach
    void setUp() throws Exception {
        reset(configurations);
        database.setURL("jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        try (Connection connection = database.getConnection(); var statement = connection.createStatement()) {
            statement.execute("create table snapshot (id bigint primary key, payload varchar(100))");
        }
        setField("logger", mock(Logger.class));
        setField("deviceService", devices);
        setField("securityIdentity", identity);
        setField("snapshotService", weld.select(JobConfigurationSnapshotService.class).get());
        setField("workflowClient", client);
        setField("temporalTaskQueue", "test");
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
    }

    private void setField(String name, Object value) throws Exception {
        Field field = JobService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(jobs, value);
    }

    private void insertSnapshot() throws Exception {
        XAConnection xa = database.getXAConnection();
        Connection connection = xa.getConnection();
        var tx = TransactionManager.transactionManager().getTransaction();
        assertNotNull(tx, "snapshot must run in a JTA transaction");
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
    void snapshotIsCommittedBeforeStartAndSurvivesOuterRollback() throws Exception {
        when(configurations.getEffectiveConfigurationPayload(device, organization)).thenAnswer(invocation -> {
            insertSnapshot();
            var payload = new ConfigurationPayload();
            payload.setId(5L);
            return payload;
        });
        var workflow = mock(ReconditionerWorkflow.class);
        when(workflow.getCurrentAction()).thenReturn(mock(nl.saxion.e6.reconditioner.workflow.StepAction.class));
        when(client.newWorkflowStub(eq(ReconditionerWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
        var manager = TransactionManager.transactionManager();
        manager.begin();
        var outer = manager.getTransaction();
        try (MockedStatic<WorkflowClient> temporal = mockStatic(WorkflowClient.class)) {
            temporal.when(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)))
                    .thenAnswer(invocation -> {
                        ReconditionerWorkflowInput input = invocation.getArgument(1);
                        assertEquals(5L, input.configurationPayloadId());
                        assertSame(outer, manager.getTransaction());
                        assertTrue(snapshotVisible(input.configurationPayloadId()), "snapshot must be committed before workflow start");
                        return null;
                    });
            jobs.startJob(1L, "serial");
            temporal.verify(() -> WorkflowClient.start(any(Functions.Func1.class), any(ReconditionerWorkflowInput.class)));
        } finally {
            manager.rollback();
        }
        assertTrue(snapshotVisible(5L), "outer rollback must not undo the snapshot");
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
            assertThrows(NotFoundException.class, () -> jobs.startJob(1L, "serial"));
            assertSame(outer, manager.getTransaction());
            assertFalse(snapshotVisible(5L));
            verifyNoInteractions(client);
        } finally {
            manager.rollback();
        }
        assertFalse(snapshotVisible(5L));
    }
}