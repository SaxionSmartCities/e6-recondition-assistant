package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.JsonArray;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonValue;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.RoleType;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.math.BigDecimal;
import java.math.BigInteger;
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

        try {
            return mapClaims(token);
        } catch (ClassCastException e) {
            throw new InvalidTokenClaimsException("Malformed token claim type");
        }
    }

    private User mapClaims(JsonWebToken token) {

        User user = new User();
        if (token.getIssuer() == null || token.getIssuer().isBlank()) {
            throw new InvalidTokenClaimsException("Missing or blank issuer claim");
        }
        user.setIssuer(token.getIssuer());
        if (token.getSubject() == null || token.getSubject().isBlank()) {
            throw new InvalidTokenClaimsException("Missing or blank subject claim");
        }
        user.setSubject(token.getSubject());
        user.setLatestAcceptedIat(extractIssuedAt(token));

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

        user.setRoles(filterKnownRoles(token.getGroups()));

        return user;
    }

    private long extractIssuedAt(JsonWebToken token) {
        Object claim = token.getClaim("iat");
        try {
            if (claim instanceof JsonNumber number) {
                return number.bigDecimalValue().longValueExact();
            }
            if (claim instanceof BigDecimal number) {
                return number.longValueExact();
            }
            if (claim instanceof BigInteger number) {
                return number.longValueExact();
            }
            if (claim instanceof Long || claim instanceof Integer
                    || claim instanceof Short || claim instanceof Byte) {
                return ((Number) claim).longValue();
            }
        } catch (ArithmeticException e) {
            throw new InvalidTokenClaimsException("Malformed issued-at claim");
        }
        throw new InvalidTokenClaimsException("Missing or malformed issued-at claim");
    }

    public Organization extractOrganization(JsonWebToken token) {
        // This is Keycloak specific fuunctionality!
        if (token == null) {
            throw new InvalidTokenClaimsException("Cannot extract organization, token is null");
        }

        try {
            return extractOrganizationClaims(token);
        } catch (ClassCastException e) {
            throw new InvalidTokenClaimsException("Malformed organization claim type");
        }
    }

    private Organization extractOrganizationClaims(JsonWebToken token) {
        JsonObject orgClaim = token.getClaim("organization");
        JsonObject orgsClaim = token.getClaim("organizations");
        if (orgClaim != null && orgsClaim != null && !orgClaim.equals(orgsClaim)) {
            throw new InvalidTokenClaimsException("Conflicting organization claims in token");
        }
        if (orgClaim == null) {
            orgClaim = orgsClaim;
        }

        if (orgClaim == null || orgClaim.isEmpty()) {
            throw new MissingOrganizationException();
        }
        if (orgClaim.size() > 1) {
            throw new InvalidTokenClaimsException("Multiple organizations in token");
        }

        String orgName = orgClaim.keySet().iterator().next();
        if (orgName == null || orgName.isBlank()) {
            throw new InvalidTokenClaimsException("Organization short name or code is missing in token");
        }
        JsonValue orgValue = orgClaim.get(orgName);

        if (orgValue == null || orgValue.getValueType() != JsonValue.ValueType.OBJECT) {
            throw new InvalidTokenClaimsException("Organization value is not an object in token");
        }
        JsonObject orgObject = orgValue.asJsonObject();
        String managedId = orgObject.getString("id", null);
        if (managedId == null || managedId.isBlank()) {
            throw new InvalidTokenClaimsException("Organization id is missing in token");
        }

        String domain = orgObject.getString("domain", null);
        if (domain == null || domain.isBlank()) {
            throw new InvalidTokenClaimsException("Organization email domain is missing in token");
        }

        JsonArray displayNameArray = orgObject.getJsonArray("displayName");
        String displayName = null;
        if (displayNameArray != null && !displayNameArray.isEmpty()) {
            displayName = displayNameArray.getString(0);
        }
        if (displayName == null || displayName.isBlank()) {
            throw new InvalidTokenClaimsException("Organization display name is missing in token");
        }

        Organization orgData = new Organization();
        orgData.setCode(orgName);
        orgData.setDisplayName(displayName);
        orgData.setManagedId(managedId);
        orgData.setEmailDomain(domain);
        // Organization status is not taken from the token, new Organization are set to ACTIVE by default.
        return orgData;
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
