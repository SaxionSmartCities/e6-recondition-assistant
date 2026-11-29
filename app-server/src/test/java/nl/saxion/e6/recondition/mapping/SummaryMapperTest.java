package nl.saxion.e6.recondition.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import nl.saxion.e6.recondition.domain.projection.EscalationSummary;
import nl.saxion.e6.recondition.domain.projection.JobSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SummaryMapperTest {
  @Spy private JavaTimeMapperImpl javaTimeMapper;
  @InjectMocks private JobSummaryMapperImpl jobMapper;
  @InjectMocks private EscalationSummaryMapperImpl escalationMapper;

  @Test
  void jobCategoryPreservesFamilyId() {
    JobSummary summary = new JobSummary();
    summary.setDeviceFamily("0001");

    assertEquals("0001", jobMapper.map(summary).getUnuCategory());
    summary.setDeviceFamily(null);
    assertNull(jobMapper.map(summary).getUnuCategory());
  }

  @Test
  void escalationCategoryPreservesFamilyId() {
    EscalationSummary summary = new EscalationSummary();
    summary.setDeviceFamily("0001");
    EscalationSummary missingFamily = new EscalationSummary();

    var results = escalationMapper.map(List.of(summary, missingFamily));
    assertEquals("0001", results[0].getUnuCategory());
    assertNull(results[1].getUnuCategory());
  }
}