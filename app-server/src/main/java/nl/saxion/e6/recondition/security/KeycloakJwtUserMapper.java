package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import nl.saxion.e6.recondition.domain.Organization;
import nl.saxion.e6.recondition.domain.RoleType;
import nl.saxion.e6.recondition.domain.User;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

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
        if (token.getIssuer() == null || token.getIssuer().isBlank()) {
            throw new InvalidTokenClaimsException("Missing or blank issuer claim");
        }
        user.setIssuer(token.getIssuer());
        user.setSubject(token.getSubject() != null ? token.getSubject() : "anonymous");

        String email = token.getClaim("email");
        if (email == null || email.isBlank()) {
            throw new InvalidTokenClaimsException("Missing or blank email claim");
        }
        user.setEmail(email);
        user.setDisplayName(token.getClaim("name"));
        // User status is not read from the token but managed locally. Default ACTIVE for new users

        if (user.getDisplayName() == null || user.getDisplayName().isEmpty()) {
            user.setDisplayName(user.getEmail());
        }

        Organization org = extractOrganization(token);
        if (org != null) {
            user.setOrganization(org);
        }

        user.setRoles(filterKnownRoles(extractRealmRoles(token)));

        return user;
    }

    public Organization extractOrganization(JsonWebToken token) {
        if (token == null) {
            throw new InvalidTokenClaimsException("Cannot extract organization, token is null");
        }

        JsonObject orgClaim = token.getClaim("organization");
        if (orgClaim == null) {
            orgClaim = token.getClaim("organizations");
        }

        if (orgClaim == null || orgClaim.isEmpty()) {
            throw new InvalidTokenClaimsException("No organizations in token: ");
        }
        if (orgClaim.size() > 1) {
            throw new InvalidTokenClaimsException("Multiple organizations in token: " + orgClaim);
        }

        String orgName = orgClaim.keySet().iterator().next();
        if (orgName == null || orgName.isBlank()) {
            throw new InvalidTokenClaimsException("Organization short name or code is missing in token: " + orgClaim);
        }
        JsonValue orgValue = orgClaim.get(orgName);

        if (orgValue == null || orgValue.getValueType() != JsonValue.ValueType.OBJECT) {
            throw new InvalidTokenClaimsException("Organization value is not an object in token: " + orgClaim);
        }
        JsonObject orgObject = orgValue.asJsonObject();
        String managedId = orgObject.getString("id", null);
        if (managedId == null || managedId.isBlank()) {
            throw new InvalidTokenClaimsException("Organization id is missing in token: " + orgClaim);
        }

        String domain = orgObject.getString("domain", null);
        if (domain == null || domain.isBlank()) {
            throw new InvalidTokenClaimsException("Organization email domain is missing in token: " + orgClaim);
        }

        JsonArray displayNameArray = orgObject.getJsonArray("displayName");
        String displayName = null;
        if (displayNameArray != null && !displayNameArray.isEmpty()) {
            displayName = displayNameArray.getString(0);
        }
        if (displayName == null || displayName.isBlank()) {
            throw new InvalidTokenClaimsException("Organization display name is missing in token: " + orgClaim);
        }

        Organization orgData = new Organization();
        orgData.setCode(orgName);
        orgData.setDisplayName(displayName);
        orgData.setManagedId(managedId);
        orgData.setEmailDomain(domain);
        // Organization status is not taken from the token, new Organization are set to ACTIVE by default.
        return orgData;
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
