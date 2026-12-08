package nl.saxion.e6.recondition.domain.entity;

import nl.saxion.e6.recondition.domain.*;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedAttributeNode;
import jakarta.persistence.NamedEntityGraph;
import jakarta.persistence.NamedSubgraph;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Represents a user of the application. Users are associated with an organization and have assigned
 * roles that determine their permissions.
 */
@NamedEntityGraph(name = User.DEFAULT_GRAPH)
@NamedEntityGraph(
    name = User.USER_ORGANIZATION_SUBGRAPH,
    attributeNodes = {
      @NamedAttributeNode(value = "organization", subgraph = "subgraph.user.organization")
    },
    subgraphs = {
      @NamedSubgraph(
          name = "subgraph.user.organization",
          attributeNodes = {@NamedAttributeNode(value = "displayName")})
    })
 @NamedEntityGraph(
    name = User.USER_ORGANIZATION,
    attributeNodes = {@NamedAttributeNode(value = "organization")})
@Entity
@Table(
    name = "app_user",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "unique_issuer_subject",
            columnNames = {"issuer", "subject"}),
        @UniqueConstraint(name = "unique_issuer_email", columnNames = {"issuer", "email"})
    })
public class User extends AbstractIdentifiable<Long> {
  /** Name of the default user entity graph. */
  public static final String DEFAULT_GRAPH = "user-default-graph";
  /** Name of the user graph including its organization. */
  public static final String USER_ORGANIZATION = "user-organization-graph";
  /** Name of the user graph with an organization subgraph. */
  public static final String USER_ORGANIZATION_SUBGRAPH = "user-organization-subgraph";

  /** Unique identifier for the user. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_id_seq")
  @SequenceGenerator(name = "user_id_seq", sequenceName = "user_id_seq", allocationSize = 1)
  private Long id;

  /** The organization the user belongs to. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "organization_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "fk_user_organization"))
  private Organization organization;

  /** Email address, unique within the issuer. */
  @Column(nullable = false)
  private String email;

  /** The trusted entity that creates and digitally signs authentication tokens (iss claim). */
  @Column(nullable = false)
  private String issuer;

  /** The user or entity authenticated by the Identity Provider (sub claim). */
  @Column(nullable = false)
  private String subject;

  /** Latest accepted token issued-at value for the user. */
  @Column(name = "latest_accepted_iat")
  private Long latestAcceptedIat;

  /** Display name of the user. */
  @Column(name = "display_name")
  private String displayName;

  /** Current status of the user account (e.g., 'ACTIVE', 'DISABLED'). */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private UserStatusType status;

  /** Set of roles assigned to the user (e.g., 'OPERATOR', 'SUPERVISOR', 'ADMINISTRATOR'). */
  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "user_role",
      joinColumns =
          @JoinColumn(name = "user_id", foreignKey = @ForeignKey(name = "fk_user_role_user")))
  @Column(name = "role_name")
  private Set<String> roles = new HashSet<>();

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getIssuer() {
    return issuer;
  }

  public void setIssuer(String issuer) {
    this.issuer = issuer;
  }

  public String getSubject() {
    return subject;
  }

  public void setSubject(String subject) {
    this.subject = subject;
  }

  public Long getLatestAcceptedIat() {
    return latestAcceptedIat;
  }

  public void setLatestAcceptedIat(Long latestAcceptedIat) {
    this.latestAcceptedIat = latestAcceptedIat;
  }

  public Organization getOrganization() {
    return organization;
  }

  public void setOrganization(Organization organization) {
    this.organization = organization;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public UserStatusType getStatus() {
    return status;
  }

  public void setStatus(UserStatusType status) {
    this.status = status;
  }

  public Set<String> getRoles() {
    return roles;
  }

  public void setRoles(Set<String> roles) {
    Set<String> copy = new HashSet<>(Objects.requireNonNull(roles, "roles"));
    this.roles.clear();
    this.roles.addAll(copy);  }

  public boolean isSame(User other) {
    return Objects.equals(issuer, other.issuer) && Objects.equals(subject, other.subject);
  }

  public boolean isAnonymous() {
    return subject == null || "anonymous".equals(subject);
  }

  @Override
  public String toString() {
    return String.format("User{%s, %s}", subject, email);
  }
}
