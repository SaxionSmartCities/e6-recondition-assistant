package nl.saxion.e6.recondition.domain.entity;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedEntityGraph;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import nl.saxion.e6.recondition.utils.TokenGenerator;
import nl.saxion.e6.recondition.utils.URIHelper;
import org.apache.commons.lang3.StringUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.Objects;
import java.util.Random;

/** Metadata and storage information for a file owned by an organization. */
@Entity
@EntityListeners(AuditListener.class)
@NamedEntityGraph(
        name = FileDescriptor.DEFAULT_GRAPH
)
@SequenceGenerator(name = "file_descriptor_sg", sequenceName = "file_descriptor_seq", allocationSize = 1, initialValue = 50)
@Table(name = "file_descriptor",
        uniqueConstraints = @UniqueConstraint(columnNames = {"index_key", "filename"}, name = "indexed_file_unique_cs"))
@Cacheable(true)
public class FileDescriptor extends AbstractIdentifiable<Long> implements Auditable {
    /** Random source for generated index keys. */
    private static final Random indexKeyRandomizer = new Random();
    /** Comparator ordering descriptors by title without regard to case. */
    public static final Comparator<FileDescriptor> BY_TITLE_CI = Comparator.comparing(FileDescriptor::getTitle, String.CASE_INSENSITIVE_ORDER);
    /** Name of the default entity graph. */
    public static final String DEFAULT_GRAPH = "file-descriptor-default-graph";

    /** Generated file descriptor identifier. */
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "file_descriptor_sg")
    private Long id;

    /** Optimistic locking version. */
    @Version
    @Column(name = "version", nullable = true)
    private Integer version;

    /** Organization owning the file. */
    @ManyToOne(optional = false)
    @JoinColumn(name = "owned_by", nullable = false, updatable = false)
    private Organization ownedBy;

    /**
     * Index key. Index key and file name are concatenated system unique.
     */
    @Size(max = 4)
    @Column(name = "index_key", nullable = true)
    private String indexKey;

    /**
     * File name. This is the name as on the file system. The file name is unique within the index key.
     */
    @Size(min = 5, max = 160)
    @NotNull
    @Column(name = "filename")
    private String filename;

    /**
     * Title of the file, the human-readable name.
     */
    @Size(max = 128)
    @Column(name = "title", nullable = true)
    private String title;

    /**
     * Mime type of the file
     */
    @Size(max = 128)
    @Column(name = "mime_type", nullable = true)
    private String mimeType;

    /**
     * File size in bytes
     */
    @Column(name = "file_size", nullable = false)
    private Integer fileSize;

    /**
     * Character set
     */
    @Size(max = 32)
    @Column(name = "charset", nullable = true)
    private String charset;

    /**
     * Checksum
     */
    @Size(max = 32)
    @Column(name = "checksum", nullable = true)
    private String checksum;

    /**
     * In case of an image: width in pixels.
     */
    @Column(name = "width")
    private Integer width;

    /**
     * In case of an image: height in pixels.
     */
    @Column(name = "height")
    private Integer height;

    /**
     * Is the file a system file (true) or a user file (false)?
     */
    @Column(name = "system_file", nullable = false)
    private boolean systemFile;

    /**
     * Is the file temporary? If so, the file can be deleted after 24 hours or after a application restart.
     */
    @Column(name = "temp_file", nullable = false)
    private boolean tempFile;

    /**
     * File content as data. Used to load keep the data while the descriptor has not been persisted yet.
     */
    @Transient
    private byte[] data;

    /** Audit information for the file record. */
    @Embedded
    private Audit audit;

    public FileDescriptor() {
    }

    public static FileDescriptor newFile(String mimeType) {
        FileDescriptor fd = new FileDescriptor();
        // Index key will cause nested folders (256 * 256)
        fd.setIndexKey(StringUtils.leftPad(Integer.toHexString(indexKeyRandomizer.nextInt(0xFFFF + 1)), 4, '0'));
        fd.setFilename(TokenGenerator.createSecureToken());
        fd.setFileSize(0);
        fd.setMimeType(mimeType);
        return fd;
    }

    public static FileDescriptor newFile(String mimeType, String charset) {
        FileDescriptor fd = newFile(mimeType);
        fd.setCharset(charset);
        return fd;
    }

    public static FileDescriptor newTempFile(String mimeType, String charset) {
        FileDescriptor fd = newFile(mimeType, charset);
        fd.setTempFile(true);
        return fd;
    }

    @Override
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getVersion() {
        return version;
    }

    public Organization getOwnedBy() {
        return ownedBy;
    }

    public void assignOwner(Organization organization) {
        if (organization == null || organization.getId() == null
                || (ownedBy != null && !Objects.equals(ownedBy.getId(), organization.getId()))) {
            throw new IllegalStateException("File owner cannot be changed");
        }
        ownedBy = organization;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public String getIndexKey() {
        return indexKey;
    }

    protected void setIndexKey(String indexKey) {
        this.indexKey = indexKey;
    }

    public String getFilename() {
        return filename;
    }

    public void setFilename(String filename) {
        this.filename = filename;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String name) {
        this.title = name;
    }

    public String getMimeType() {
        return mimeType;
    }

    protected void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public Integer getFileSize() {
        return fileSize;
    }

    public void setFileSize(Integer fileSize) {
        this.fileSize = fileSize;
    }

    public String getCharset() {
        return charset;
    }

    public void setCharset(String charset) {
        this.charset = charset;
    }

    public String getChecksum() {
        return checksum;
    }

    public void setChecksum(String checksum) {
        this.checksum = checksum;
    }

    public Integer getWidth() {
        return width;
    }

    public void setWidth(Integer width) {
        this.width = width;
    }

    public Integer getHeight() {
        return height;
    }

    public void setHeight(Integer height) {
        this.height = height;
    }

    public boolean isSystemFile() {
        return systemFile;
    }

    public void setSystemFile(boolean systemFile) {
        this.systemFile = systemFile;
    }

    public boolean isTempFile() {
        return tempFile;
    }

    public void setTempFile(boolean tempFile) {
        this.tempFile = tempFile;
    }

    public Path getFilePath() {
        return Paths.get(indexKey.substring(0, 2), indexKey.substring(2), filename);
    }

    public String getResource() {
        return String.format("%s/%s/%s", indexKey.substring(0, 2), indexKey.substring(2), URIHelper.encodePathSegment(filename, StandardCharsets.UTF_8));
    }

    public byte[] getData() {
        return data;
    }

    public void setData(byte[] data) {
        this.data = data;
    }

    @Override
    public Audit getAudit() {
        return audit;
    }

    @Override
    public void setAudit(Audit audit) {
        this.audit = audit;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FileDescriptor that)) {
            return false;
        }

        if (!indexKey.equals(that.indexKey)) {
            return false;
        }
        return getFilename().equals(that.getFilename());
    }

    @Override
    public int hashCode() {
        int result = indexKey.hashCode();
        result = 31 * result + getFilename().hashCode();
        return result;
    }

    @Override
    public String toString() {
        return getFilePath().toString();
    }

}
