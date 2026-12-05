package nl.saxion.e6.recondition.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.Persistence;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import org.junit.jupiter.api.Test;

class UserTechnicianLookupTest {
  @Test
  void findsOnlyActiveTechniciansInRequestedOrganization() throws Exception {
    try (var factory = Persistence.createEntityManagerFactory("migration-metadata", Map.of(
        "jakarta.persistence.jdbc.url", "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1",
        "jakarta.persistence.jdbc.driver", "org.h2.Driver", "hibernate.hbm2ddl.auto", "create-drop"));
         var em = factory.createEntityManager()) {
      var dao = new UserDao();
      var field = UserDao.class.getDeclaredField("em");
      field.setAccessible(true);
      field.set(dao, em);
      em.getTransaction().begin();
      var first = organization("first");
      var second = organization("second");
      em.persist(first);
      em.persist(second);
      var eligible = user(first, "eligible", UserStatusType.ACTIVE, "Technician");
      em.persist(eligible);
      var supervisor = user(first, "supervisor", UserStatusType.ACTIVE, "SUPERVISOR");
      em.persist(supervisor);
      var multiRole = user(first, "multi", UserStatusType.ACTIVE, "technician");
      multiRole.setRoles(Set.of("SUPERVISOR", "technician"));
      em.persist(multiRole);
      var administrator = user(first, "administrator", UserStatusType.ACTIVE, "administrator");
      em.persist(administrator);
      em.persist(user(first, "disabled", UserStatusType.DISABLED, "technician"));
      em.persist(user(first, "disabled-supervisor", UserStatusType.DISABLED, "supervisor"));
      em.persist(user(first, "operator", UserStatusType.ACTIVE, "operator"));
      em.persist(user(second, "other", UserStatusType.ACTIVE, "technician"));
      em.getTransaction().commit();
      em.clear();
      assertEquals(List.of(administrator.getId(), eligible.getId(), multiRole.getId(), supervisor.getId()),
          dao.findActiveTechnicians(first.getId()).stream().map(User::getId).toList());
      assertEquals(1, dao.findActiveTechnicians(second.getId()).size());
      assertEquals(List.of(), dao.findActiveTechnicians(-1).stream().map(User::getId).toList());
    }
  }

  private Organization organization(String name) {
    var org = new Organization();
    org.setManagedId(name);
    org.setCode(name);
    org.setDisplayName(name);
    org.setEmailDomain(name + ".example");
    org.setStatus(OrgStatusType.ACTIVE);
    return org;
  }

  private User user(Organization org, String name, UserStatusType status, String role) {
    var user = new User();
    user.setOrganization(org);
    user.setIssuer("issuer");
    user.setSubject(name);
    user.setEmail(name + "@example.com");
    user.setDisplayName(name);
    user.setStatus(status);
    user.setRoles(Set.of(role));
    return user;
  }
}