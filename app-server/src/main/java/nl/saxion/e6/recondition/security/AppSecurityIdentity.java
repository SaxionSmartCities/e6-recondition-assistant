package nl.saxion.e6.recondition.security;

import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import nl.saxion.e6.recondition.domain.OrgStatusType;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.domain.UserStatusType;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.security.Principal;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

public class AppSecurityIdentity implements SecurityIdentity {

  private final JsonWebToken token;
  private User realUser;

  public AppSecurityIdentity(JsonWebToken token) {
    this.token = token;
  }

  @Override
  public Principal getPrincipal() {
    return token;
  }

  @Override
  public JsonWebToken getToken() {
    return token;
  }

  @Override
  public User getRealUser() {
    if (realUser == null) {
      realUser = createUserFromToken(getToken());
    }
    return realUser;
  }

  public void setRealUser(User realUser) {
    this.realUser = realUser;
  }

  @Override
  public boolean isAnonymous() {
    return token == null || token.getName() == null || "anonymous".equals(token.getName());
  }

  @Override
  public String toString() {
    return getRealUser().toString();
  }

  /**
   * Creates a User object from a Keycloak Access Token.
   *
   * @param token the token
   * @return The user object or null if no token is available.
   */
  private User createUserFromToken(JsonWebToken token) {
    User user = null;
    if (token != null) {
      user = new User();
      user.setStatus(UserStatusType.ACTIVE);
      user.setIssuer(token.getIssuer());
      user.setSubject(token.getSubject());
      user.setEmail(token.getClaim("email"));
      if (user.getSubject() == null) {
        user.setSubject("anonymous");
      }

      var org = extractOrganization(token);
      if (org != null) {
        user.setOrganization(org);
      }

      Set<String> roles = extractRealmRoles(token);
      user.setRoles(roles);
    }
    return user;
  }

  private Organization extractOrganization(JsonWebToken token) {
    if (token == null) {
      return null;
    }

    // MicroProfile JWT returns JSON Objects as jakarta.json.JsonObject
    JsonObject orgClaim = token.getClaim("organization");
    if (orgClaim == null) {
      orgClaim = token.getClaim("organizations");
    }

    if (orgClaim == null || orgClaim.isEmpty()) {
      return null;
    }

    // Read the first entry in the organization map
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
      orgData.setCode(orgName); // Short name without spaces
      orgData.setDisplayName(displayName);
      orgData.setManagedId(managedId);
      orgData.setEmailDomain(domain);
      orgData.setStatus(OrgStatusType.ACTIVE);
      return orgData;
    }

    return null;
  }

  private Set<String> extractRealmRoles(JsonWebToken token) {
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

}
