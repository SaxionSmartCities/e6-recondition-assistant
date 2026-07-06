package nl.saxion.e6.recondition.filter;

public class ConfigurationVersionFilter extends BaseFilter {

  public ConfigurationVersionFilter() {}

  public ConfigurationVersionFilter(String sortDir) {
    super(SortDirection.valueOf(sortDir, SortDirection.DESC));
  }
}
