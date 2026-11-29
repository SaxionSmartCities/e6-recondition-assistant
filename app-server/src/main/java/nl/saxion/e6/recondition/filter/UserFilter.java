package nl.saxion.e6.recondition.filter;

public class UserFilter extends BaseFilter {

  public UserFilter() {}

  public UserFilter(String sortDir) {
    super(SortDirection.valueOf(sortDir, SortDirection.DESC));
  }
}
