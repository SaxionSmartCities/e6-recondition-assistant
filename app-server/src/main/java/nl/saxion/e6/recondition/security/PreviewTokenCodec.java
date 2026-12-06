package nl.saxion.e6.recondition.security;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/** Signs preview claims; callers must separately authorize both issuance and use. */
@Dependent
public class PreviewTokenCodec {
  private static final Duration LIFETIME = Duration.ofHours(1);
  private static final int MAX_TOKEN_LENGTH = 512;
  private final byte[] key;
  private final Clock clock;

  @Inject
  public PreviewTokenCodec(
      @ConfigProperty(name = "nl.saxion.e6.recondition.preview.signing-key")
          Optional<String> signingKey) {
    this(signingKey, Clock.systemUTC());
  }

  PreviewTokenCodec(Optional<String> signingKey, Clock clock) {
    this.clock = clock;
    byte[] decoded = null;
    try {
      if (signingKey.isPresent()) {
        decoded = Base64.getDecoder().decode(signingKey.get());
      }
    } catch (IllegalArgumentException ignored) {
      // An invalid key disables the codec, rather than disabling the application.
    }
    this.key = decoded != null && decoded.length >= 32 ? decoded : null;
  }

  /** Issues a token for an already authorized snapshot. */
  public String issue(long snapshotId, String checksum, long organizationId) {
    requireKey();
    if (snapshotId <= 0 || organizationId <= 0 || !validChecksum(checksum)) {
      throw new IllegalArgumentException("Invalid preview claims");
    }
    long expiresAt = clock.instant().plus(LIFETIME).getEpochSecond();
    String payload = "1:" + snapshotId + ":" + organizationId + ":" + expiresAt + ":" + checksum;
    String encoded = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(payload.getBytes(StandardCharsets.US_ASCII));
    return encoded + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(encoded));
  }

  /** Returns authenticated claims only; this does not authorize the caller or snapshot. */
  public Optional<Claims> verify(String token) {
    requireKey();
    if (token == null || token.length() > MAX_TOKEN_LENGTH) {
      return Optional.empty();
    }
    String[] parts = token.split("\\.", -1);
    if (parts.length != 2) {
      return Optional.empty();
    }
    try {
      byte[] signature = Base64.getUrlDecoder().decode(parts[1]);
      byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[0]);
      var encoder = Base64.getUrlEncoder().withoutPadding();
      if (signature.length != 32 || !encoder.encodeToString(signature).equals(parts[1])
          || !encoder.encodeToString(payloadBytes).equals(parts[0])
          || !MessageDigest.isEqual(sign(parts[0]), signature)) {
        return Optional.empty();
      }
      String payload = new String(payloadBytes, StandardCharsets.US_ASCII);
      String[] fields = payload.split(":", -1);
      if (fields.length != 5 || !fields[0].equals("1") || !validChecksum(fields[4])) {
        return Optional.empty();
      }
      long snapshotId = Long.parseLong(fields[1]);
      long organizationId = Long.parseLong(fields[2]);
      long expiresAt = Long.parseLong(fields[3]);
      if (snapshotId <= 0 || organizationId <= 0 || expiresAt <= clock.instant().getEpochSecond()) {
        return Optional.empty();
      }
      return Optional.of(new Claims(snapshotId, fields[4], organizationId, Instant.ofEpochSecond(expiresAt)));
    } catch (IllegalArgumentException | java.time.DateTimeException e) {
      return Optional.empty();
    }
  }

  private static boolean validChecksum(String checksum) {
    if (checksum == null || checksum.length() != 44) {
      return false;
    }
    try {
      byte[] bytes = Base64.getDecoder().decode(checksum);
      return bytes.length == 32 && Base64.getEncoder().encodeToString(bytes).equals(checksum);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private void requireKey() {
    if (key == null) {
      throw new IllegalStateException("Preview signing key is missing or invalid");
    }
  }

  private byte[] sign(String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key, "HmacSHA256"));
      return mac.doFinal(payload.getBytes(StandardCharsets.US_ASCII));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Preview token signing unavailable", e);
    }
  }

  public record Claims(long snapshotId, String checksum, long organizationId, Instant expiresAt) {}
}