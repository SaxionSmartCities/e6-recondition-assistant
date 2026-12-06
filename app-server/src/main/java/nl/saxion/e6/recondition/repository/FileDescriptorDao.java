package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import nl.saxion.e6.recondition.domain.entity.FileDescriptor;
import org.slf4j.Logger;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * File descriptor DAO
 *
 * @author Jaap Reitsma
 *
 */
@ApplicationScoped
@Typed(FileDescriptorDao.class)
public class FileDescriptorDao extends AbstractDao<FileDescriptor, Long> {
    @Inject
    private Logger log;

    @Inject
    private EntityManager em;

    public FileDescriptorDao() {
        super(Long.class, FileDescriptor.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /**
     * Checks whether a file with this name exists.
     *
     * @param key      the key of the file.
     * @param filename the name of the file.
     * @return true if it exists
     */
    public boolean fileExists(String key, String filename) {
        Long count = em.createQuery(
                        "select count(*) from FileDescriptor f where f.indexKey = :indexKey AND f.filename = :name", Long.class)
                .setParameter("name", filename)
                .setParameter("indexKey", key)
                .getSingleResult();
        return count > 0;
    }

    public FileDescriptor findByFilename(String filename) {
        if (filename != null) {
            // Skip the key prefix
            filename = filename.substring(filename.lastIndexOf("/") + 1);
        }
        List<FileDescriptor> fds = em.createQuery(
                        "select f from FileDescriptor f where f.filename = :filename", FileDescriptor.class)
                .setParameter("filename", filename)
                .getResultList();
        return fds.isEmpty() ? null : fds.get(0);
    }

    public List<Long> listTempFilesCreatedMoreThanHoursAgo(int hours) {
        Instant expiration = Instant.now().minus(hours, ChronoUnit.HOURS);
        return em.createQuery(
                        "select f.id from FileDescriptor f where f.tempFile = true and f.audit.createdAt < :exp", Long.class)
                .setParameter("exp", expiration)
                .getResultList();
    }
}
