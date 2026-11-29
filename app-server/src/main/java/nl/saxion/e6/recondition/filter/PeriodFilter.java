package nl.saxion.e6.recondition.filter;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import nl.saxion.e6.recondition.validation.ValidPeriod;

@ValidPeriod
public class PeriodFilter extends BaseFilter {
  /** For development purposes. Used to validate the since and until parameters. */
  @NotNull private LocalDateTime now = LocalDateTime.now();

  /** ============================== Selection based on time */
  private LocalDateTime since;

  private LocalDateTime until;

  public PeriodFilter() {
    super();
  }

  public PeriodFilter(SortDirection sortDirection) {
    super(sortDirection);
  }

  public LocalDateTime getNow() {
    return now;
  }

  public void setNow(LocalDateTime now) {
    this.now = now;
  }

  public LocalDateTime getSince() {
    return since;
  }

  public void setSince(LocalDateTime since) {
    this.since = since;
  }

  public final void setSince(OffsetDateTime since) {
    if (since != null) {
      this.since = since.toLocalDateTime();
    }
  }

  public LocalDateTime getUntil() {
    return until;
  }

  public void setUntil(LocalDateTime until) {
    this.until = until;
  }

  public final void setUntil(OffsetDateTime until) {
    if (until != null) {
      this.until = until.toLocalDateTime();
    }
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    if (since != null) {
      builder.append("since=");
      builder.append(DateTimeFormatter.ISO_INSTANT.format(since));
      builder.append(" ");
    }
    if (until != null) {
      builder.append("until=");
      builder.append(DateTimeFormatter.ISO_INSTANT.format(until));
      builder.append(" ");
    }
    builder.append(super.toString());
    return builder.toString();
  }
}
