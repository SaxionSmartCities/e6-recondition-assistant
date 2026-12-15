package nl.saxion.e6.recondition.resource.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;

import java.util.HashSet;

import nl.saxion.e6.recondition.api.v1.ConfigurationVersionsApi;
import nl.saxion.e6.recondition.api.v1.model.CreateRuleRequest;
import nl.saxion.e6.recondition.api.v1.model.CreateSectionRequest;
import nl.saxion.e6.recondition.api.v1.model.UpdateRuleRequest;
import nl.saxion.e6.recondition.api.v1.model.UpdateSectionRequest;
import nl.saxion.e6.recondition.api.v1.model.UpdateVersionSettingsRequest;
import nl.saxion.e6.recondition.api.v1.model.VersionSettingsWriteResponse;
import nl.saxion.e6.recondition.mapping.RuleWriteMapper;
import nl.saxion.e6.recondition.mapping.SectionWriteMapper;
import nl.saxion.e6.recondition.mapping.PublicationImpactMapper;
import nl.saxion.e6.recondition.service.ConfigurationReadService;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import nl.saxion.e6.recondition.service.PublicationImpactService;
import nl.saxion.e6.recondition.service.ConfigurationWriteService.RuleExecutionSettings;
import nl.saxion.e6.recondition.service.dto.RuleWriteRequest;
import nl.saxion.e6.recondition.service.dto.SectionWriteRequest;

@RequestScoped
public class ConfigurationVersionsResource implements ConfigurationVersionsApi {
    @Inject
    private ConfigurationReadService configurationReadService;
    @Inject
    private ConfigurationWriteService configurationWriteService;
    @Inject
    private SectionWriteMapper mapper;
    @Inject
    private RuleWriteMapper ruleMapper;
    @Inject
    private PublicationImpactService publicationImpactService;

    @Override
    public Response getPublicationImpact(Long versionId) {
        if (versionId == null || versionId <= 0) return Response.status(Status.BAD_REQUEST).build();
        return Response.ok(PublicationImpactMapper.map(publicationImpactService.calculate(versionId))).build();
    }

    @Override
    public Response updateConfigurationVersionSettings(Long versionId, UpdateVersionSettingsRequest request) {
        if (versionId == null || versionId <= 0 || request == null
                || request.getRecordVersion() == null || request.getRecordVersion() < 0) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        var result = configurationWriteService.updateVersionSettings(versionId, request.getRecordVersion(),
                request.getFamilyOnlyStart(), request.getTypeUsesFamily());
        return Response.ok(new VersionSettingsWriteResponse().id(result.id()).recordVersion(result.recordVersion())).build();
    }

    @Override
    public Response getConfigurationVersion(Long versionId) {
        if (versionId == null || versionId <= 0) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        return Response.ok(configurationReadService.getVersion(versionId)).build();
    }

    @Override
    public Response deleteConfigurationVersion(Long versionId) {
        if (versionId == null || versionId <= 0) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        configurationWriteService.deleteDraft(versionId);
        return Response.noContent().build();
    }

    @Override
    public Response listConfigurationVersionSectionDefinitions(Long versionId) {
        if (versionId == null || versionId <= 0) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        return Response.ok(configurationReadService.listSectionDefinitions(versionId)).build();
    }

    @Override
    public Response createRule(Long versionId, CreateRuleRequest request) {
        if (versionId == null || versionId <= 0 || request == null) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        RuleWriteRequest mapped = ruleMapper.map(request);
        if (!validRule(mapped) || mapped.ruleKey() == null || mapped.ruleKey().isBlank()) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        return Response.status(Status.CREATED)
                .entity(ruleMapper.map(configurationWriteService.createRule(versionId, mapped,
                        new RuleExecutionSettings(request.getFixable(), request.getCorrectiveAction(), request.getPhotoRequired()))))
                .build();
    }

    @Override
    public Response updateRule(Long versionId, Long ruleId, UpdateRuleRequest request) {
        if (versionId == null || versionId <= 0 || ruleId == null || ruleId <= 0
                || request == null || request.getRecordVersion() == null || request.getRecordVersion() < 0) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        RuleWriteRequest mapped = ruleMapper.map(request);
        if (!validRule(mapped)) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        return Response.ok(ruleMapper.map(configurationWriteService.updateRule(versionId, ruleId, mapped,
                        new RuleExecutionSettings(request.getFixable(), request.getCorrectiveAction(), request.getPhotoRequired()))))
                .build();
    }

    private boolean validRule(RuleWriteRequest request) {
        return request != null
                && request.ruleType() != null
                && request.displayName() != null && !request.displayName().isBlank()
                && (request.deviceFamilyId() == null || request.deviceFamilyId() > 0);
    }

    @Override
    public Response createSection(Long versionId, CreateSectionRequest request) {
        if (versionId == null || versionId <= 0 || request == null) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        SectionWriteRequest mapped = mapper.map(request);
        if (!valid(mapped)) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        return Response.status(Status.CREATED)
                .entity(mapper.map(configurationWriteService.createSection(versionId, mapped)))
                .build();
    }

    @Override
    public Response updateSection(Long versionId, Long sectionId, UpdateSectionRequest request) {
        if (versionId == null || versionId <= 0 || sectionId == null || sectionId <= 0
                || request == null || request.getRecordVersion() == null || request.getRecordVersion() < 0) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        SectionWriteRequest mapped = mapper.map(request);
        if (!valid(mapped)) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        return Response.ok(mapper.map(configurationWriteService.updateSection(versionId, sectionId, mapped)))
                .build();
    }

    @Override
    public Response deleteSection(Long versionId, Long sectionId) {
        if (versionId == null || versionId <= 0 || sectionId == null || sectionId <= 0) {
            return Response.status(Status.BAD_REQUEST).build();
        }
        configurationWriteService.deleteSection(versionId, sectionId);
        return Response.noContent().build();
    }

    private boolean valid(SectionWriteRequest request) {
        return request != null
                && request.sectionDefinitionKey() != null
                && !request.sectionDefinitionKey().isBlank()
                && request.overrideMode() != null
                && request.required() != null
                && request.sortOrder() != null
                && (request.ruleIds() != null || request.ruleLinks() != null)
                && (request.ruleIds() == null || (request.ruleIds().stream().allMatch(id -> id != null && id > 0)
                && new HashSet<>(request.ruleIds()).size() == request.ruleIds().size()));
    }
}