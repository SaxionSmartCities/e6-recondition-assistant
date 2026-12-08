package nl.saxion.e6.recondition.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.OptimisticLockException;
import java.time.OffsetDateTime;
import java.util.Optional;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.repository.JobDao;
import org.junit.jupiter.api.Test;

class JobRevisionBoundaryTest {
  @Test
  void locksWithinOrganizationAndChecksRevision() {
    var jobs = mock(JobDao.class);
    var boundary = new JobRevisionBoundary();
    boundary.jobs = jobs;
    var id = 1L;
    var job = nl.saxion.e6.recondition.JobFixtures.job(id, 1, 2, 3, 4, "IN_PROGRESS", OffsetDateTime.now());
    when(jobs.lock(id, 1)).thenReturn(Optional.of(job));
    assertSame(job, boundary.lock(id, 1).orElseThrow());
    assertTrue(boundary.lock(id, 2).isEmpty());
    assertDoesNotThrow(() -> boundary.requireRevision(job, 0));
    assertThrows(OptimisticLockException.class, () -> boundary.requireRevision(job, 1));
  }
}