package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.Objects;

/**
 * Stores the tenant or organization using the application. Supports multi-tenancy by linking users
 * and configurations to specific organizations.
 */
@Entity
@Table(name = "organization")
public class Organization extends AbstractIdentifiable<Long> {

    /**
     * Unique identifier for the organization.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "organization_id_seq")
    @SequenceGenerator(name = "organization_id_seq", sequenceName = "organization_id_seq", allocationSize = 1)
    private Long id;

    /**
     * Version of the record, maintained to detect concurrent updates.
     */
    @Version
    @Column(name = "record_version", nullable = false)
    private int version;

    /**
     * The external id provided by the IDM.
     */
    @Column(name = "managed_id", nullable = false)
    private String managedId;

    /**
     * Display name of the organization.
     */
    @Column(name = "display_name", nullable = false)
    private String displayName;

    /**
     * Unique stable code for the organization.
     */
    @Column(nullable = false, unique = true)
    private String code;

    /**
     * Unique email domain for this organization. Will be used to match new users with an
     * organization.
     */
    @Column(name = "email_domain", nullable = false, unique = true)
    private String emailDomain;

    /**
     * Current status of the organization (e.g., 'ACTIVE', 'INACTIVE').
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrgStatusType status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getManagedId() {
        return managedId;
    }

    public void setManagedId(String managedId) {
        this.managedId = managedId;
    }

    public final boolean isSame(Organization that) {
        if (!(that.equals(this))) {
            return false;
        }
        return Objects.equals(managedId, that.managedId) &&
                Objects.equals(displayName, that.displayName) &&
                Objects.equals(code, that.code) &&
                Objects.equals(emailDomain, that.emailDomain) &&
                status == that.status;
    }

    @Override
    public final boolean equals(Object o) {
        if (!(o instanceof Organization that)) {
            return false;
        }
        if (!super.equals(o)) {
            return false;
        }

        return managedId.equals(that.managedId);
    }

    @Override
    public int hashCode() {
        int result = super.hashCode();
        result = 31 * result + managedId.hashCode();
        return result;
    }
}
