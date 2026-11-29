package nl.saxion.e6.recondition.filter;

import jakarta.validation.constraints.NotNull;

public class BaseFilter {
  @NotNull private SortDirection sortDir = SortDirection.ASC;

  public BaseFilter() {}

  public BaseFilter(SortDirection sortDirection) {
    this.sortDir = sortDirection;
  }

  public SortDirection getSortDir() {
    return sortDir;
  }

  public void setSortDir(SortDirection sortDir) {
    this.sortDir = sortDir;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    if (sortDir != null) {
      builder.append("sort=");
      builder.append(sortDir);
    }
    return builder.toString();
  }
}
