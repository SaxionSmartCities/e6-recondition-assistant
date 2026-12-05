package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import java.util.Set;
import nl.saxion.e6.recondition.domain.entity.Organization;
import nl.saxion.e6.recondition.domain.entity.User;
import nl.saxion.e6.recondition.exceptions.InvalidTokenClaimsException;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KeycloakJwtUserMapperTest {

  private KeycloakJwtUserMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new KeycloakJwtUserMapper();
  }

  @Test
  void testMapToUser_NullToken() {
    assertNull(mapper.mapToUser(null));
  }

  @Test
  void testMapToUser_WithGroupsAndOtherRoles_UsesKnownGroupsOnly() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getClaim("iat")).thenReturn(100L);
    when(token.getIssuer()).thenReturn("https://auth.example.com/realms/test");
    when(token.getSubject()).thenReturn("user-123");
    when(token.getClaim("email")).thenReturn("user@example.com");
    when(token.getClaim("organization")).thenReturn(validOrganization());

    JsonObject realmAccess =
        Json.createObjectBuilder()
            .add(
                "roles",
                Json.createArrayBuilder()
                    .add("administrator")
                    .add("offline_access")
                    .add("default-roles-test")
                    .build())
            .build();

    JsonObject resourceAccess =
        Json.createObjectBuilder()
            .add(
                "account",
                Json.createObjectBuilder()
                    .add(
                        "roles",
                        Json.createArrayBuilder()
                            .add("manage-account")
                            .add("manage-account-links")
                            .add("view-profile")
                            .build())
                    .build())
            .add(
                "recondition-app",
                Json.createObjectBuilder()
                    .add(
                        "roles",
                        Json.createArrayBuilder()
                            .add("technician")
                            .add("supervisor")
                            .add("custom-unknown-role")
                            .build())
                    .build())
            .build();

    when(token.getClaim("realm_access")).thenReturn(realmAccess);
    when(token.getClaim("resource_access")).thenReturn(resourceAccess);
    when(token.getGroups()).thenReturn(Set.of("operator", "offline_access", "default-roles-test"));

    User user = mapper.mapToUser(token);
    assertNotNull(user);
    assertEquals("user-123", user.getSubject());
    assertEquals("user@example.com", user.getEmail());

    Set<String> roles = user.getRoles();
    assertEquals(Set.of("operator"), roles);
    assertFalse(roles.contains("manage-account"));
    assertFalse(roles.contains("view-profile"));
    assertFalse(roles.contains("offline_access"));
    assertFalse(roles.contains("administrator"));
  }

  @Test
  void testMapToUser_WithUnknownResourceRolesOnly_ReturnsEmptyRoles() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getClaim("iat")).thenReturn(100L);
    when(token.getSubject()).thenReturn("user-456");
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getClaim("email")).thenReturn("user@example.com");
    when(token.getClaim("organization")).thenReturn(validOrganization());

    JsonObject resourceAccess =
        Json.createObjectBuilder()
            .add(
                "account",
                Json.createObjectBuilder()
                    .add(
                        "roles",
                        Json.createArrayBuilder()
                            .add("manage-account")
                            .add("manage-account-links")
                            .add("view-profile")
                            .build())
                    .build())
            .build();

    when(token.getClaim("resource_access")).thenReturn(resourceAccess);

    User user = mapper.mapToUser(token);
    assertNotNull(user);
    assertTrue(user.getRoles().isEmpty());
  }

  @Test
  void testMapToUser_WithAdministratorRoleInResourceAccess_IgnoresRole() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getClaim("iat")).thenReturn(100L);
    when(token.getSubject()).thenReturn("admin-user");
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getClaim("email")).thenReturn("admin@example.com");
    when(token.getClaim("organization")).thenReturn(validOrganization());

    JsonObject resourceAccess =
        Json.createObjectBuilder()
            .add(
                "recondition-service",
                Json.createObjectBuilder()
                    .add("roles", Json.createArrayBuilder().add("administrator").build())
                    .build())
            .build();

    when(token.getClaim("resource_access")).thenReturn(resourceAccess);

    User user = mapper.mapToUser(token);
    assertNotNull(user);
    assertTrue(user.getRoles().isEmpty());
  }

  @Test
  void testMapToUser_WithOrganization() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getClaim("iat")).thenReturn(100L);
    when(token.getSubject()).thenReturn("user-org");
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getClaim("email")).thenReturn("user@example.com");

    JsonObject orgClaim =
        Json.createObjectBuilder()
            .add(
                "saxion",
                Json.createObjectBuilder()
                    .add("id", "org-id-1")
                    .add("domain", "saxion.nl")
                    .add("displayName", Json.createArrayBuilder().add("Saxion University").build())
                    .build())
            .build();

    when(token.getClaim("organization")).thenReturn(orgClaim);

    User user = mapper.mapToUser(token);
    assertNotNull(user);
    assertNotNull(user.getOrganization());
    assertEquals("saxion", user.getOrganization().getCode());
    assertEquals("Saxion University", user.getOrganization().getDisplayName());
    assertEquals("org-id-1", user.getOrganization().getManagedId());
    assertEquals("saxion.nl", user.getOrganization().getEmailDomain());
  }

  @Test
  void testExtractOrganization_NullAndEmpty() {
    assertThrows(InvalidTokenClaimsException.class, () -> mapper.extractOrganization(null));

    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getClaim("organization")).thenReturn(null);
    when(token.getClaim("organizations")).thenReturn(null);
    assertThrows(InvalidTokenClaimsException.class, () -> mapper.extractOrganization(token));
  }

  private JsonObject validOrganization() {
    return Json.createObjectBuilder()
        .add("org", Json.createObjectBuilder()
            .add("id", "org-id")
            .add("domain", "example.com")
            .add("displayName", Json.createArrayBuilder().add("Organization")))
        .build();
  }

  @Test
  void testMapToUser_NullGroups_ReturnsEmptyRoles() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getClaim("iat")).thenReturn(100L);
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getSubject()).thenReturn("subject");
    when(token.getClaim("email")).thenReturn("user@example.com");
    when(token.getClaim("organization")).thenReturn(validOrganization());
    when(token.getGroups()).thenReturn(null);

    assertTrue(mapper.mapToUser(token).getRoles().isEmpty());
  }

  @Test
  void rejectsMissingOrBlankSubject() {
    JsonWebToken token = validToken();
    for (String subject : new String[] {null, "", "  "}) {
      when(token.getSubject()).thenReturn(subject);
      assertThrows(InvalidTokenClaimsException.class, () -> mapper.mapToUser(token));
    }
  }

  @Test
  void rejectsMalformedIdentityClaims() {
    for (String claim : new String[] {"email", "name", "organization", "organizations"}) {
      JsonWebToken token = validToken();
      when(token.getClaim(claim)).thenReturn(123);
      assertThrows(InvalidTokenClaimsException.class, () -> mapper.mapToUser(token), claim);
    }
  }

  @Test
  void rejectsMalformedOrganizationFields() {
    for (String field : new String[] {"id", "domain", "displayName"}) {
      JsonObject details = Json.createObjectBuilder()
          .add("id", "org-id")
          .add("domain", "example.com")
          .add("displayName", Json.createArrayBuilder().add("Organization"))
          .add(field, 123)
          .build();
      JsonWebToken token = validToken();
      when(token.getClaim("organization"))
          .thenReturn(Json.createObjectBuilder().add("org", details).build());
      assertThrows(InvalidTokenClaimsException.class, () -> mapper.extractOrganization(token), field);
    }
    JsonWebToken token = validToken();
    when(token.getClaim("organization")).thenReturn(Json.createObjectBuilder()
        .add("org", Json.createObjectBuilder().add("id", "id").add("domain", "example.com")
            .add("displayName", Json.createArrayBuilder().add(123))).build());
    assertThrows(InvalidTokenClaimsException.class, () -> mapper.extractOrganization(token));
  }

  @Test
  void rejectsConflictingOrganizationClaimsButAcceptsMatchingClaims() {
    JsonWebToken token = validToken();
    when(token.getClaim("organizations")).thenReturn(validOrganization());
    assertEquals("org", mapper.extractOrganization(token).getCode());
    when(token.getClaim("organizations")).thenReturn(Json.createObjectBuilder()
        .add("other", Json.createObjectBuilder().add("id", "other-id")
            .add("domain", "other.com")
            .add("displayName", Json.createArrayBuilder().add("Other"))).build());
    assertThrows(InvalidTokenClaimsException.class, () -> mapper.extractOrganization(token));
  }

  @Test
  void acceptsPluralOrganizationClaimAlone() {
    JsonWebToken token = validToken();
    when(token.getClaim("organization")).thenReturn(null);
    when(token.getClaim("organizations")).thenReturn(validOrganization());
    assertEquals("org", mapper.mapToUser(token).getOrganization().getCode());
  }

  @Test
  @SuppressWarnings({"rawtypes", "unchecked"})
  void rejectsMalformedGroupEntries() {
    JsonWebToken token = validToken();
    when(token.getGroups()).thenReturn((Set) Set.of(123));
    assertThrows(InvalidTokenClaimsException.class, () -> mapper.mapToUser(token));
  }

  private JsonWebToken validToken() {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getClaim("iat")).thenReturn(100L);
    when(token.getIssuer()).thenReturn("issuer");
    when(token.getSubject()).thenReturn("subject");
    when(token.getClaim("email")).thenReturn("user@example.com");
    when(token.getClaim("organization")).thenReturn(validOrganization());
    return token;
  }

  @Test
  void validatesIssuedAtClaim() {
    JsonWebToken token = validToken();
    assertEquals(100L, mapper.mapToUser(token).getLatestAcceptedIat());
    for (Object invalid : new Object[] {"100", 1.5, new java.math.BigDecimal("1.5"),
        new java.math.BigInteger("9223372036854775808")}) {
      when(token.getClaim("iat")).thenReturn(invalid);
      assertThrows(InvalidTokenClaimsException.class, () -> mapper.mapToUser(token));
    }
    when(token.getClaim("iat")).thenReturn(null);
    assertThrows(InvalidTokenClaimsException.class, () -> mapper.mapToUser(token));
    when(token.getClaim("iat")).thenReturn(Json.createValue(101));
    assertEquals(101L, mapper.mapToUser(token).getLatestAcceptedIat());
  }

}
