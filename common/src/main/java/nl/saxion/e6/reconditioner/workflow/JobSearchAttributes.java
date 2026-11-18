package nl.saxion.e6.reconditioner.workflow;

import io.temporal.common.SearchAttributeKey;

public final class JobSearchAttributes {
    public static final SearchAttributeKey<String> JOB_STATUS =
            SearchAttributeKey.forKeyword("JobStatus");
    public static final SearchAttributeKey<Long> OPERATOR_ID =
            SearchAttributeKey.forLong("OperatorId");
    public static final SearchAttributeKey<Long> ORGANIZATION_ID =
            SearchAttributeKey.forLong("OrganizationId");
    public static final SearchAttributeKey<String> DEVICE_ID =
            SearchAttributeKey.forKeyword("DeviceId");
    public static final SearchAttributeKey<Long> DEVICE_TYPE_ID =
            SearchAttributeKey.forLong("DeviceTypeId");
    public static final SearchAttributeKey<String> DEVICE_FAMILY =
            SearchAttributeKey.forKeyword("DeviceFamily");

    private JobSearchAttributes() {}
}