package nl.saxion.e6.recondition.filter;

import nl.saxion.e6.recondition.domain.DeviceFamily;

public class DeviceTypeFilter extends BaseFilter {

    private DeviceFamily deviceFamily;

    public DeviceTypeFilter() {
    }

    public DeviceTypeFilter(String sortDir) {
        super(SortDirection.valueOf(sortDir, SortDirection.ASC));
    }

    public DeviceTypeFilter(SortDirection sortDir) {
        super(sortDir);
    }

    public DeviceFamily getDeviceFamily() {
        return deviceFamily;
    }

    public void setDeviceFamily(DeviceFamily deviceFamily) {
        this.deviceFamily = deviceFamily;
    }

    @Override
    public String toString() {
        var builder = new StringBuilder();
        if (deviceFamily != null) {
            builder.append("dc=");
            builder.append(deviceFamily);
            builder.append(" ");
        }
        builder.append(super.toString());
        return builder.toString();
    }

}
