package nl.saxion.e6.recondition.filter;

public enum SortDirection {
  ASC,
  DESC;

  public static SortDirection valueOf(String sortDir, SortDirection defaultSortBy) {
    return sortDir == null ? defaultSortBy : SortDirection.valueOf(sortDir);
  }
}
