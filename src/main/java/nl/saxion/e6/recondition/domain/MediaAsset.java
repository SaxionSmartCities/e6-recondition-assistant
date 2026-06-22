package nl.saxion.e6.recondition.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import nl.saxion.e6.recondition.domain.support.AbstractIdentifiable;

import java.time.OffsetDateTime;

/** Stores references to media files (photos, videos, etc.) kept in object storage. */
@Entity
@Table(name = "media_asset")
public class MediaAsset extends AbstractIdentifiable<Long> {

  /** Unique identifier for the media asset. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "media_asset_id_seq")
  @SequenceGenerator(
      name = "media_asset_id_seq",
      sequenceName = "media_asset_id_seq",
      allocationSize = 1)
  private Long id;

  /** The URI where the media asset is stored in object storage. */
  @Column(name = "storage_uri", nullable = false)
  private String storageUri;

  /** The MIME type of the media asset (e.g., 'image/jpeg', 'video/mp4'). */
  @Column(name = "media_type", nullable = false)
  private String mediaType;

  /** Checksum of the media file to ensure data integrity. */
  private String checksum;

  /** Optional caption or description for the media asset. */
  private String caption;

  /** Timestamp when the media asset record was created. */
  @Column(name = "created_at", columnDefinition = "timestamptz DEFAULT now()")
  private OffsetDateTime createdAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getStorageUri() {
    return storageUri;
  }

  public void setStorageUri(String storageUri) {
    this.storageUri = storageUri;
  }

  public String getMediaType() {
    return mediaType;
  }

  public void setMediaType(String mediaType) {
    this.mediaType = mediaType;
  }

  public String getChecksum() {
    return checksum;
  }

  public void setChecksum(String checksum) {
    this.checksum = checksum;
  }

  public String getCaption() {
    return caption;
  }

  public void setCaption(String caption) {
    this.caption = caption;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
