package nl.saxion.e6.recondition.filter;

public class DeviceFamilyFilter extends BaseFilter {

    private String categoryEu6;
    private String categoryEu10;
    private boolean standardOnly;

    public DeviceFamilyFilter() {
    }

    public DeviceFamilyFilter(String sortDir) {
        super(SortDirection.valueOf(sortDir, SortDirection.ASC));
    }

    public DeviceFamilyFilter(SortDirection sortDir) {
        super(sortDir);
    }

    public String getCategoryEu6() {
        return categoryEu6;
    }

    public void setCategoryEu6(String categoryEu6) {
        this.categoryEu6 = categoryEu6;
    }

    public String getCategoryEu10() {
        return categoryEu10;
    }

    public void setCategoryEu10(String categoryEu10) {
        this.categoryEu10 = categoryEu10;
    }

    public boolean isStandardOnly() {
        return standardOnly;
    }

    public void setStandardOnly(boolean standardOnly) {
        this.standardOnly = standardOnly;
    }

    @Override
    public String toString() {
        var builder = new StringBuilder();
        if (categoryEu6 != null) {
            builder.append("eu6=");
            builder.append(categoryEu6);
            builder.append(" ");
        }
        if (categoryEu10 != null) {
            builder.append("eu10=");
            builder.append(categoryEu10);
            builder.append(" ");
        }
        builder.append("standardOnly=");
        builder.append(standardOnly);
        builder.append(" ");
        builder.append(super.toString());
        return builder.toString();
    }

}
