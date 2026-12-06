package nl.saxion.e6.recondition.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PreviewTokenCodecTest {
  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
  private static final String CHECKSUM = Base64.getEncoder().encodeToString(new byte[32]);

  private PreviewTokenCodec codec(String key, Instant now) {
    return new PreviewTokenCodec(Optional.ofNullable(key), Clock.fixed(now, ZoneOffset.UTC));
  }

  @Test
  void roundTripAndExpiryBoundary() {
    var codec = codec(KEY, NOW);
    String token = codec.issue(12, CHECKSUM, 34);
    var claims = codec.verify(token).orElseThrow();
    assertEquals(12, claims.snapshotId());
    assertEquals(34, claims.organizationId());
    assertEquals(CHECKSUM, claims.checksum());
    assertEquals(NOW.plusSeconds(3600), claims.expiresAt());
    assertTrue(codec(KEY, NOW.plusSeconds(3599)).verify(token).isPresent());
    assertTrue(codec(KEY, NOW.plusSeconds(3600)).verify(token).isEmpty());
  }

  @Test
  void rejectsTamperingMalformedAndWrongKey() {
    var codec = codec(KEY, NOW);
    String token = codec.issue(12, CHECKSUM, 34);
    int dot = token.indexOf('.');
    String payload = token.substring(0, dot);
    String signature = token.substring(dot + 1);
    assertTrue(codec.verify((payload.charAt(0) == 'A' ? "B" : "A") + payload.substring(1) + "." + signature).isEmpty());
    assertTrue(codec.verify(payload + "." + (signature.charAt(0) == 'A' ? "B" : "A") + signature.substring(1)).isEmpty());
    byte[] differentKey = new byte[32];
    differentKey[0] = 1;
    assertTrue(codec(Base64.getEncoder().encodeToString(differentKey), NOW).verify(token).isEmpty());
    for (String invalid : new String[] {"", "a.b.c", "a.!", "x".repeat(513)}) {
      assertTrue(codec.verify(invalid).isEmpty());
    }
    assertTrue(codec.verify(null).isEmpty());
  }

  @Test
  void missingInvalidOrShortKeyFailsClosed() {
    for (String key : new String[] {null, "", "not base64!", Base64.getEncoder().encodeToString(new byte[31])}) {
      var codec = codec(key, NOW);
      assertThrows(IllegalStateException.class, () -> codec.issue(1, CHECKSUM, 1));
      assertThrows(IllegalStateException.class, () -> codec.verify("invalid"));
    }
  }

  @Test
  void rejectsInvalidClaimsOnIssue() {
    var codec = codec(KEY, NOW);
    assertThrows(IllegalArgumentException.class, () -> codec.issue(0, CHECKSUM, 1));
    assertThrows(IllegalArgumentException.class, () -> codec.issue(1, CHECKSUM, 0));
    assertThrows(IllegalArgumentException.class, () -> codec.issue(1, "invalid", 1));
    assertThrows(IllegalArgumentException.class, () -> codec.issue(1, null, 1));
  }
}