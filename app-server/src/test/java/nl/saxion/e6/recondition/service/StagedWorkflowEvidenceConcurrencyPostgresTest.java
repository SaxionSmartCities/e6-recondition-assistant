package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Persistence;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import jakarta.ws.rs.ClientErrorException;
import nl.saxion.e6.recondition.PostgresTestDatabase;
import nl.saxion.e6.recondition.domain.EvidenceContext;
import nl.saxion.e6.recondition.domain.entity.FileDescriptor;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.jaxrs.PublicFileServlet;
import nl.saxion.e6.recondition.repository.FileDescriptorDao;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.JobWorkflowStateDao;
import nl.saxion.e6.recondition.repository.StagedWorkflowEvidenceDao;
import nl.saxion.e6.recondition.security.SecurityIdentity;
import org.flywaydb.core.Flyway;
import org.jboss.weld.junit5.WeldInitiator;
import org.jboss.weld.junit5.WeldJunit5Extension;
import org.jboss.weld.junit5.WeldSetup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.sql.DataSource;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Real DAOs and file storage; transaction completion callbacks are driven by the test.
 */
@ExtendWith(WeldJunit5Extension.class)
class StagedWorkflowEvidenceConcurrencyPostgresTest {
    @WeldSetup
    public WeldInitiator weld = WeldInitiator.from(TestIdentity.class).build();

    @ApplicationScoped
    public static class TestIdentity implements SecurityIdentity {
        private static final ThreadLocal<User> USER = new ThreadLocal<>();

        public java.security.Principal getPrincipal() {
            return null;
        }

        public org.eclipse.microprofile.jwt.JsonWebToken getToken() {
            return null;
        }

        public User getRealUser() {
            return USER.get();
        }

        public boolean isAnonymous() {
            return false;
        }
    }

    @TempDir
    Path root;

    @Test
    void stagedPhotoSurvivesReloadAndIsServedFromPersistedPath() throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        var imageOutput = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), "png", imageOutput));
        byte[] image = imageOutput.toByteArray();
        UUID id = UUID.randomUUID();
        try (var db = new PostgresTestDatabase(url)) {
            var source = db.source();
            Flyway.configure().dataSource(source).load().migrate();
            db.clearSeedData();
            try (var c = source.getConnection(); var s = c.createStatement()) {
                s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
                s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE')");
            }
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source))) {
                var callbacks = new ArrayList<Synchronization>();
                StagedWorkflowEvidenceService.Result result;
                var writer = factory.createEntityManager();
                try {
                    writer.getTransaction().begin();
                    result = service(writer, callbacks).stagePreStart(id, "start-token", EvidenceContext.INTAKE, "image/png", image);
                    writer.getTransaction().commit();
                    callbacks.forEach(sync -> sync.afterCompletion(Status.STATUS_COMMITTED));
                } finally {
                    if (writer.getTransaction().isActive()) writer.getTransaction().rollback();
                    writer.close();
                    TestIdentity.USER.remove();
                }
                factory.getCache().evictAll();
                String persistedPath;
                var reader = factory.createEntityManager();
                try {
                    var entry = inject(new StagedWorkflowEvidenceDao(), "em", reader).find(id);
                    var descriptor = reader.find(FileDescriptor.class, entry.fileId());
                    persistedPath = descriptor.getResource();
                    assertEquals(result.filePath(), persistedPath);
                    assertEquals(EvidenceContext.INTAKE, entry.context());
                    assertEquals("image/png", entry.contentType());
                    assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(image)), entry.sha256());
                    assertEquals("image/png", descriptor.getMimeType());
                    assertEquals(image.length, descriptor.getFileSize());
                    assertEquals(2, descriptor.getWidth());
                    assertEquals(3, descriptor.getHeight());
                    assertArrayEquals(image, Files.readAllBytes(root.resolve(descriptor.getFilePath())));
                } finally {
                    reader.close();
                }

                var servlet = inject(new PublicFileServlet(), "rootFolder", root.toString());
                var config = mock(ServletConfig.class);
                var context = mock(ServletContext.class);
                when(config.getServletContext()).thenReturn(context);
                when(context.getMimeType(any())).thenReturn("image/png");
                servlet.init(config);
                var request = mock(HttpServletRequest.class);
                var response = mock(HttpServletResponse.class);
                when(request.getMethod()).thenReturn("GET");
                when(request.getPathInfo()).thenReturn("/" + persistedPath);
                when(request.getDateHeader(any())).thenReturn(-1L);
                var body = new ByteArrayOutputStream();
                when(response.getOutputStream()).thenReturn(new ServletOutputStream() {
                    public boolean isReady() { return true; }
                    public void setWriteListener(WriteListener listener) { }
                    public void write(int value) { body.write(value); }
                });
                servlet.service((ServletRequest) request, (ServletResponse) response);
                assertArrayEquals(image, body.toByteArray());
                verify(response).setContentLengthLong(image.length);
                verify(response).setContentType("image/png");
            }
        }
    }

    @Test
    void distinctUploadsRejectStaleRevision() throws Exception {
        exercise("stale");
    }

    @Test
    void exactRetryReturnsOriginalResult() throws Exception {
        exercise("exact");
    }

    @Test
    void conflictingRetryIsRejected() throws Exception {
        exercise("conflict");
    }

    @Test
    void rollbackAllowsWaitingUploadAndRemovesFile() throws Exception {
        exercise("rollback");
    }

    private void exercise(String scenario) throws Exception {
        String url = System.getenv("TEST_POSTGRES_URL");
        assumeTrue(url != null && !url.isBlank(), "TEST_POSTGRES_URL not configured");
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), "png", out);
        byte[] image = out.toByteArray();
        UUID job = UUID.randomUUID(), id = UUID.randomUUID();
        try (var db = new PostgresTestDatabase(url)) {
            var source = db.source();
            Flyway.configure().dataSource(source).load().migrate();
            db.clearSeedData();
            try (var c = source.getConnection(); var s = c.createStatement()) {
                s.execute("INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0)");
                s.execute("INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE')");
                s.execute("INSERT INTO device_family(id) VALUES (101)");
                s.execute("INSERT INTO device_type(id, device_family) VALUES (101, 101)");
                s.execute("INSERT INTO device(id, organization_id, identifier, device_type_id) VALUES (101, 101, 'serial', 101)");
                s.execute("INSERT INTO configuration_payload(id, payload, schema_version, checksum, record_version, created_at, created_by) VALUES (101, '{}', '1', 'test', 0, now(), 101)");
                s.execute("INSERT INTO job(id, organization_id, device_id, operator_id, configuration_payload_id, status, action_revision, created_at) VALUES ('" + job + "', 101, 101, 101, 101, 'IN_PROGRESS', 0, now())");
                s.execute("INSERT INTO job_workflow_state(job_id, snapshot, lifecycle) VALUES ('" + job + "', '{}', 'IN_PROGRESS')");
            }
            try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of("jakarta.persistence.nonJtaDataSource", source));
                 var executor = Executors.newSingleThreadExecutor()) {
                var first = factory.createEntityManager();
                var callbacks = new ArrayList<Synchronization>();
                try {
                    first.getTransaction().begin();
                    var original = service(first, callbacks).stageJob(id, job, 0, EvidenceContext.DEFECT, "image/png", image);
                    assertEquals(1L, original.revision());
                    Path originalPath = root.resolve(original.filePath());
                    assertTrue(Files.exists(originalPath));
                    int blocker = pid(first);
                    var waitingPid = new CompletableFuture<Integer>();
                    var waiting = executor.submit(() -> {
                        var second = factory.createEntityManager();
                        var secondCallbacks = new ArrayList<Synchronization>();
                        try {
                            second.getTransaction().begin();
                            var service = service(second, secondCallbacks);
                            waitingPid.complete(pid(second));
                            UUID retryId = scenario.equals("stale") ? UUID.randomUUID() : id;
                            EvidenceContext context = scenario.equals("conflict") ? EvidenceContext.FINAL : EvidenceContext.DEFECT;
                            if (scenario.equals("stale")) {
                                assertThrows(OptimisticLockException.class, () -> service.stageJob(retryId, job, 0, context, "image/png", image));
                                second.getTransaction().rollback();
                                return null;
                            }
                            if (scenario.equals("conflict")) {
                                assertEquals(409, assertThrows(ClientErrorException.class, () -> service.stageJob(retryId, job, 0, context, "image/png", image)).getResponse().getStatus());
                                second.getTransaction().rollback();
                                return null;
                            }
                            var result = service.stageJob(retryId, job, 0, context, "image/png", image);
                            second.getTransaction().commit();
                            secondCallbacks.forEach(sync -> sync.afterCompletion(Status.STATUS_COMMITTED));
                            return result;
                        } finally {
                            if (second.getTransaction().isActive()) {
                                second.getTransaction().rollback();
                            }
                            second.close();
                            TestIdentity.USER.remove();
                        }
                    });
                    assertBlockedBy(source, waitingPid.get(10, TimeUnit.SECONDS), blocker);
                    assertFalse(waiting.isDone());
                    if (scenario.equals("rollback")) {
                        first.getTransaction().rollback();
                        callbacks.forEach(sync -> sync.afterCompletion(Status.STATUS_ROLLEDBACK));
                        assertFalse(Files.exists(originalPath));
                    } else {
                        first.getTransaction().commit();
                        callbacks.forEach(sync -> sync.afterCompletion(Status.STATUS_COMMITTED));
                    }
                    var result = waiting.get(10, TimeUnit.SECONDS);
                    if (scenario.equals("exact")) {
                        assertEquals(original, result);
                    }
                    if (scenario.equals("rollback")) {
                        assertEquals(1L, result.revision());
                        assertTrue(Files.exists(root.resolve(result.filePath())));
                    }
                    try (var c = source.getConnection(); var s = c.createStatement(); var rs = s.executeQuery("SELECT record_version, workflow_write_count, (SELECT count(*) FROM staged_workflow_evidence), (SELECT count(*) FROM file_descriptor), (SELECT count(*) FROM file_descriptor WHERE created_at IS NOT NULL AND created_by = 101) FROM job WHERE id = '" + job + "'")) {
                        assertTrue(rs.next());
                        assertEquals(1, rs.getLong(1));
                        assertEquals(1, rs.getLong(2));
                        assertEquals(1, rs.getInt(3));
                        assertEquals(1, rs.getInt(4));
                        assertEquals(1, rs.getInt(5));
                    }
                    if (scenario.equals("exact")) {
                        first.getTransaction().begin();
                        var descriptor = first.createQuery("select f from FileDescriptor f", FileDescriptor.class).getSingleResult();
                        descriptor.setTitle("updated");
                        first.getTransaction().commit();
                        try (var c = source.getConnection(); var s = c.createStatement(); var rs = s.executeQuery("SELECT modified_at IS NOT NULL, modified_by FROM file_descriptor")) {
                            assertTrue(rs.next());
                            assertTrue(rs.getBoolean(1));
                            assertEquals(101, rs.getLong(2));
                        }
                    }
                } finally {
                    if (first.getTransaction().isActive()) {
                        first.getTransaction().rollback();
                    }
                    first.close();
                    TestIdentity.USER.remove();
                }
            }
        }
    }

    private StagedWorkflowEvidenceService service(EntityManager em, ArrayList<Synchronization> callbacks) throws Exception {
        var actor = em.find(User.class, 101L);
        TestIdentity.USER.set(actor);
        var auth = mock(JobAuthorization.class);
        when(auth.access(false)).thenReturn(actor);
        var identity = mock(SecurityIdentity.class);
        when(identity.getRealUser()).thenReturn(actor);
        var files = new FileManager();
        inject(files, "identity", identity);
        inject(files, "fileLibraryRoot", root.toString());
        inject(files, "logger", LoggerFactory.getLogger(getClass()));
        inject(files, "fileDescriptorDao", inject(new FileDescriptorDao(), "em", em));
        var jobs = inject(new JobDao(), "em", em);
        var boundary = new JobRevisionBoundary();
        boundary.jobs = jobs;
        var registry = mock(TransactionSynchronizationRegistry.class);
        doAnswer(invocation -> {
            callbacks.add(invocation.getArgument(0));
            return null;
        }).when(registry).registerInterposedSynchronization(any());
        var service = new StagedWorkflowEvidenceService();
        service.authorization = auth;
        service.revisions = boundary;
        service.jobs = jobs;
        service.states = inject(new JobWorkflowStateDao(), "em", em);
        service.evidence = inject(new StagedWorkflowEvidenceDao(), "em", em);
        service.files = files;
        service.transactions = registry;
        service.logger = LoggerFactory.getLogger(getClass());
        return service;
    }

    private static <T> T inject(T target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
        return target;
    }

    private static int pid(EntityManager em) {
        return ((Number) em.createNativeQuery("select pg_backend_pid()").getSingleResult()).intValue();
    }

    private static void assertBlockedBy(DataSource source, int waiting, int blocker) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (var c = source.getConnection(); var s = c.prepareStatement("select ? = any(pg_blocking_pids(?))")) {
                s.setInt(1, blocker);
                s.setInt(2, waiting);
                try (var rows = s.executeQuery()) {
                    rows.next();
                    if (rows.getBoolean(1)) {
                        return;
                    }
                }
            }
            Thread.sleep(25);
        }
        fail("upload did not block on the job lock");
    }
}
