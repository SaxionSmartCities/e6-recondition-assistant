package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.persistence.NoResultException;
import jakarta.persistence.Persistence;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.entity.JobStartRequest;
import nl.saxion.e6.recondition.domain.entity.JobStartRequestId;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.domain.projection.JobStartRequestDetails;
import org.junit.jupiter.api.Test;

class JobStartRequestDaoTest {
  @Test
  void findsRequestByOrganizationActorAndToken() throws Exception {
    try (var factory = Persistence.createEntityManagerFactory("job-persistence-test", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"));
         var em = factory.createEntityManager()) {
      var dao = new JobStartRequestDao();
      var field = JobStartRequestDao.class.getDeclaredField("em");
      field.setAccessible(true);
      field.set(dao, em);
      var jobId = 1L;
      em.getTransaction().begin();
      var organization = new Organization();
      organization.setManagedId("org");
      organization.setCode("org");
      organization.setDisplayName("Organization");
      organization.setEmailDomain("example.com");
      organization.setStatus(OrgStatusType.ACTIVE);
      em.persist(organization);
      var actor = new User();
      actor.setOrganization(organization);
      actor.setIssuer("issuer");
      actor.setSubject("subject");
      actor.setEmail("actor@example.com");
      actor.setStatus(UserStatusType.ACTIVE);
      em.persist(actor);
      var device = new Device(organization.getId(), "device", 3);
      em.persist(device);
      var payload = JobTestFixtures.payload(em, "payload");
      var job = new Job(jobId, organization, device, actor, payload, JobStatus.IN_PROGRESS, OffsetDateTime.now());
      em.persist(job);
      var organizationId = organization.getId();
      var actorId = actor.getId();
      em.createNativeQuery("insert into job_start_request (organization_id, actor_id, token, device_type_id, device_identifier, job_id) values (:org, :actor, 'token', 3, 'device', :job)")
          .setParameter("org", organizationId).setParameter("actor", actorId)
          .setParameter("job", jobId).executeUpdate();
      em.getTransaction().commit();
      em.clear();
      var request = em.find(JobStartRequest.class, new JobStartRequestId(organizationId, actorId, "token"));
      assertEquals(organizationId, request.getOrganization().getId());
      assertEquals(actorId, request.getActor().getId());
      assertEquals(jobId, request.getJob().getId());
      assertEquals("org", request.getOrganization().getManagedId());
      assertEquals("subject", request.getActor().getSubject());
      assertEquals(new JobStartRequestDetails(3, "device", jobId), dao.find(organizationId, actorId, "token"));
      assertThrows(NoResultException.class, () -> dao.find(organizationId + 1, actorId, "token"));
      assertThrows(NoResultException.class, () -> dao.find(organizationId, actorId + 1, "token"));
      assertThrows(NoResultException.class, () -> dao.find(organizationId, actorId, "other"));
    }
  }
}