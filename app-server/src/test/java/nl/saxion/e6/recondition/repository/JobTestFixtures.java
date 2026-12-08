package nl.saxion.e6.recondition.repository;

import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.UserStatusType;
import nl.saxion.e6.recondition.domain.entity.ConfigurationPayload;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;

final class JobTestFixtures {
  private JobTestFixtures() {}

  static Organization organization(EntityManager em, String name) {
    var organization = new Organization();
    organization.setCode(name);
    organization.setDisplayName(name);
    organization.setEmailDomain(name + ".test");
    organization.setManagedId(name);
    organization.setStatus(OrgStatusType.ACTIVE);
    em.persist(organization);
    return organization;
  }

  static User user(EntityManager em, Organization organization, String name) {
    var user = new User();
    user.setOrganization(organization);
    user.setEmail(name + "@example.test");
    user.setIssuer("test");
    user.setSubject(name);
    user.setStatus(UserStatusType.ACTIVE);
    em.persist(user);
    return user;
  }

  static ConfigurationPayload payload(EntityManager em, String name) {
    em.flush();
    em.createNativeQuery("INSERT INTO configuration_payload "
        + "(payload, schema_version, checksum, record_version, created_at, created_by) "
        + "VALUES ('{}', '1', :checksum, 0, CURRENT_TIMESTAMP, (SELECT MIN(id) FROM app_user))")
        .setParameter("checksum", name).executeUpdate();
    return em.createQuery("SELECT p FROM ConfigurationPayload p WHERE p.checksum = :checksum", ConfigurationPayload.class)
        .setParameter("checksum", name).getSingleResult();
  }
}