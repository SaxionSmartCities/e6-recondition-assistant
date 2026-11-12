package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.RoleType;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import org.eclipse.microprofile.jwt.JsonWebToken;

@ApplicationScoped
public class KeycloakJwtUserMapper {

  /**
   * Creates a User object from a Keycloak Access Token.
   *
   * @param token the token
   * @return The user object or null if no token is available.
   */
  public User mapToUser(JsonWebToken token) {
    if (token == null) {
      return null;
    }

    User user = new User();
    user.setStatus(UserStatusType.ACTIVE);
    user.setIssuer(token.getIssuer());
    user.setSubject(token.getSubject() != null ? token.getSubject() : "anonymous");
    user.setEmail(token.getClaim("email"));

    Organization org = extractOrganization(token);
    if (org != null) {
      user.setOrganization(org);
    }

    Set<String> realmRoles = extractRealmRoles(token);
    Set<String> resourceRoles = extractResourceRoles(token);
    Set<String> allRoles = new HashSet<>();
    allRoles.addAll(realmRoles);
    allRoles.addAll(resourceRoles);
    user.setRoles(filterKnownRoles(allRoles));

    return user;
  }

  public Organization extractOrganization(JsonWebToken token) {
    if (token == null) {
      return null;
    }

    JsonObject orgClaim = token.getClaim("organization");
    if (orgClaim == null) {
      orgClaim = token.getClaim("organizations");
    }

    if (orgClaim == null || orgClaim.isEmpty()) {
      return null;
    }

    String orgName = orgClaim.keySet().iterator().next();
    JsonValue orgValue = orgClaim.get(orgName);

    if (orgValue != null && orgValue.getValueType() == JsonValue.ValueType.OBJECT) {
      JsonObject orgObject = orgValue.asJsonObject();
      String managedId = orgObject.getString("id", null);
      String domain = orgObject.getString("domain", null);
      JsonArray displayNameArray = orgObject.getJsonArray("displayName");
      String displayName = null;
      if (displayNameArray != null && !displayNameArray.isEmpty()) {
        displayName = displayNameArray.getString(0);
      }

      Organization orgData = new Organization();
      orgData.setCode(orgName);
      orgData.setDisplayName(displayName);
      orgData.setManagedId(managedId);
      orgData.setEmailDomain(domain);
      orgData.setStatus(OrgStatusType.ACTIVE);
      return orgData;
    }

    return null;
  }

  public Set<String> extractRealmRoles(JsonWebToken token) {
    if (token == null) {
      return Collections.emptySet();
    }

    JsonObject realmAccess = token.getClaim("realm_access");
    if (realmAccess == null || realmAccess.isEmpty()) {
      return Collections.emptySet();
    }

    JsonArray rolesArray = realmAccess.getJsonArray("roles");
    if (rolesArray == null || rolesArray.isEmpty()) {
      return Collections.emptySet();
    }

    return rolesArray.getValuesAs(JsonString.class).stream()
        .map(JsonString::getString)
        .collect(Collectors.toUnmodifiableSet());
  }

  public Set<String> extractResourceRoles(JsonWebToken token) {
    if (token == null) {
      return Collections.emptySet();
    }

    JsonObject resourceAccess = token.getClaim("resource_access");
    if (resourceAccess == null || resourceAccess.isEmpty()) {
      return Collections.emptySet();
    }

    Set<String> roles = new HashSet<>();
    for (String resourceKey : resourceAccess.keySet()) {
      JsonValue resourceValue = resourceAccess.get(resourceKey);
      if (resourceValue != null && resourceValue.getValueType() == JsonValue.ValueType.OBJECT) {
        JsonObject resourceObject = resourceValue.asJsonObject();
        JsonArray rolesArray = resourceObject.getJsonArray("roles");
        if (rolesArray != null && !rolesArray.isEmpty()) {
          for (JsonString roleString : rolesArray.getValuesAs(JsonString.class)) {
            roles.add(roleString.getString());
          }
        }
      }
    }
    return Collections.unmodifiableSet(roles);
  }

  public Set<String> filterKnownRoles(Set<String> roles) {
    if (roles == null || roles.isEmpty()) {
      return Collections.emptySet();
    }
    return roles.stream()
        .filter(this::isKnownRole)
        .collect(Collectors.toUnmodifiableSet());
  }

  private boolean isKnownRole(String role) {
    if (role == null) {
      return false;
    }
    try {
      RoleType.fromRolename(role);
      return true;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }
}
