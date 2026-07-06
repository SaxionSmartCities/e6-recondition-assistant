package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Stores the tenant or organization using the application. Supports multi-tenancy by linking users
 * and configurations to specific organizations.
 */
@Entity
@Table(name = "organization")
@EntityListeners(AuditListener.class)
public class Organization extends AbstractIdentifiable<Long> implements Auditable {

  /** Unique identifier for the organization. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "organization_id_seq")
  @SequenceGenerator(
      name = "organization_id_seq",
      sequenceName = "organization_id_seq",
      allocationSize = 1)
  private Long id;

  /** Version of the record, maintained to detect concurrent updates. */
  @Version
  @Column(name = "record_version", nullable = false)
  private int version;

  /** Audit information for the organization. */
  @Embedded private Audit audit;

  /** Display name of the organization. */
  @Column(name = "display_name", nullable = false)
  private String displayName;

  /** Unique stable code for the organization. */
  @Column(nullable = false, unique = true)
  private String code;

  /**
   * Unique email domain for this organization. Will be used to match new users with an
   * organization.
   */
  @Column(name = "email_domain", nullable = false, unique = true)
  private String emailDomain;

  /** Current status of the organization (e.g., 'ACTIVE', 'INACTIVE'). */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private OrgStatusType status;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Audit getAudit() {
    return audit;
  }

  public void setAudit(Audit audit) {
    this.audit = audit;
  }

  public String getEmailDomain() {
    return emailDomain;
  }

  public void setEmailDomain(String emailDomain) {
    this.emailDomain = emailDomain;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String name) {
    this.displayName = name;
  }

  public String getCode() {
    return code;
  }

  public void setCode(String code) {
    this.code = code;
  }

  public OrgStatusType getStatus() {
    return status;
  }

  public void setStatus(OrgStatusType status) {
    this.status = status;
  }

  public int getVersion() {
    return version;
  }
}
