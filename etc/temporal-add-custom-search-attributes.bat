@echo off
echo Add custom search attributes to temporal

set "NAMESPACE=default"
set "TEMPORAL=.\temporal.exe"

echo on
@REM %TEMPORAL% operator search-attribute list --namespace "%NAMESPACE%"

@REM Attributes are only created if not already present.

%TEMPORAL% operator search-attribute create --namespace "%NAMESPACE%" --name="JobStatus" --type="Keyword"
%TEMPORAL% operator search-attribute create --namespace "%NAMESPACE%" --name="OperatorId" --type="Int"
%TEMPORAL% operator search-attribute create --namespace "%NAMESPACE%" --name="OrganizationId" --type="Int"
%TEMPORAL% operator search-attribute create --namespace "%NAMESPACE%" --name="DeviceId" --type="Keyword"
%TEMPORAL% operator search-attribute create --namespace "%NAMESPACE%" --name="DeviceTypeId" --type="Int"
@REM At most 3 Int fields, see https://docs.temporal.io/search-attribute
@REM Represent familily id as a UNU-key, zero-padded.
%TEMPORAL% operator search-attribute create --namespace "%NAMESPACE%" --name="DeviceFamily" --type="Keyword"

%TEMPORAL% operator search-attribute list --namespace "%NAMESPACE%"
