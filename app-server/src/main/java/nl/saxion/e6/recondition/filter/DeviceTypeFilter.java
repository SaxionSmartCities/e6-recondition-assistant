package nl.saxion.e6.recondition.filter;

import nl.saxion.e6.recondition.domain.entity.DeviceFamily;

public class DeviceTypeFilter extends BaseFilter {

    private DeviceFamily deviceFamily;
    private String search;
    private Long availableToOrganizationId;

    public DeviceTypeFilter() {
    }

    public DeviceTypeFilter(String sortDir) {
        super(SortDirection.valueOf(sortDir, SortDirection.ASC));
    }

    public DeviceTypeFilter(SortDirection sortDir) {
        super(sortDir);
    }

    public Long getAvailableToOrganizationId() {
        return availableToOrganizationId;
    }

    public void setAvailableToOrganizationId(Long availableToOrganizationId) {
        this.availableToOrganizationId = availableToOrganizationId;
    }

    public DeviceFamily getDeviceFamily() {
        return deviceFamily;
    }

    public void setDeviceFamily(DeviceFamily deviceFamily) {
        this.deviceFamily = deviceFamily;
    }

    public String getSearch() {
        return search;
    }

    public void setSearch(String search) {
        this.search = search;
    }

    @Override
    public String toString() {
        var builder = new StringBuilder();
        if (search != null) {
            builder.append("q=");
            builder.append(search);
            builder.append(" ");
        }
        if (deviceFamily != null) {
            builder.append("dc=");
            builder.append(deviceFamily);
            builder.append(" ");
        }
        builder.append(super.toString());
        return builder.toString();
    }

}
