package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.persistence.NoResultException;
import jakarta.persistence.Persistence;
import java.util.Map;
import java.util.UUID;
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
      var jobId = UUID.randomUUID();
      em.getTransaction().begin();
      em.createNativeQuery("insert into job_start_request (organization_id, actor_id, token, device_type_id, device_identifier, job_id) values (1, 2, 'token', 3, 'device', :job)")
          .setParameter("job", jobId).executeUpdate();
      em.getTransaction().commit();
      assertEquals(new JobStartRequestDetails(3, "device", jobId), dao.find(1, 2, "token"));
      assertThrows(NoResultException.class, () -> dao.find(2, 2, "token"));
      assertThrows(NoResultException.class, () -> dao.find(1, 3, "token"));
      assertThrows(NoResultException.class, () -> dao.find(1, 2, "other"));
    }
  }
}