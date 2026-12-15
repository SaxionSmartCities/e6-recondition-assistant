package nl.saxion.e6.recondition.resource.v1;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import nl.saxion.e6.recondition.api.v1.ConfigurationSetsApi;
import nl.saxion.e6.recondition.api.v1.model.CreateConfigurationSetRequest;
import nl.saxion.e6.recondition.api.v1.model.CreateDraftVersionRequest;
import nl.saxion.e6.recondition.api.v1.model.UpdateConfigurationSetRequest;
import nl.saxion.e6.recondition.api.v1.model.PublishConfigurationRequest;
import nl.saxion.e6.recondition.api.v1.model.PublicationError;
import nl.saxion.e6.recondition.domain.ConfigSetScopeType;
import nl.saxion.e6.recondition.mapping.ConfigurationSetWriteMapper;
import nl.saxion.e6.recondition.mapping.PublicationImpactMapper;
import nl.saxion.e6.recondition.service.ConfigurationReadService;
import nl.saxion.e6.recondition.service.ConfigurationWriteService;
import nl.saxion.e6.recondition.service.PublicationConflictException;

@RequestScoped
public class ConfigurationSetsResource implements ConfigurationSetsApi {

  @Inject private ConfigurationWriteService configurationWriteService;
  @Inject private ConfigurationSetWriteMapper mapper;
  @Inject private ConfigurationReadService configurationReadService;

  @Override
  public Response publishConfigurationVersion(Long setId, Long versionId, PublishConfigurationRequest request) {
    if (setId == null || setId <= 0 || versionId == null || versionId <= 0 || request == null
        || request.getCandidateRevision() == null || request.getCandidateRevision() < 0
        || request.getFingerprint() == null || request.getFingerprint().isBlank() || request.getConfirmGaps() == null) {
      return Response.status(Status.BAD_REQUEST).build();
    }
    try {
      configurationWriteService.publish(setId, versionId, request.getCandidateRevision(), request.getFingerprint(), request.getConfirmGaps());
      return Response.noContent().build();
    } catch (PublicationConflictException ex) {
      var error = new PublicationError().code(PublicationError.CodeEnum.valueOf(ex.code().name()))
          .message(ex.getMessage()).conflicts(ex.conflicts().stream().map(PublicationImpactMapper::map).toList());
      return Response.status(Status.CONFLICT).entity(error).build();
    }
  }

  @Override
  public Response listConfigurationSets() {
    return Response.ok(configurationReadService.listSets()).build();
  }

  @Override
  public Response listConfigurationVersions(Long setId) {
    if (setId == null || setId <= 0) {
      return Response.status(Status.BAD_REQUEST).build();
    }
    return Response.ok(configurationReadService.listVersions(setId)).build();
  }

  @Override
  public Response createConfigurationSet(CreateConfigurationSetRequest request) {
    if (request == null
        || (request.getDeviceTypeId() == null) == (request.getDeviceFamilyId() == null)
        || (request.getDeviceTypeId() != null && request.getDeviceTypeId() <= 0)
        || (request.getDeviceFamilyId() != null && request.getDeviceFamilyId() <= 0)
        || request.getScopeType() == null
        || request.getDisplayName() == null
        || request.getDisplayName().isBlank()
        || (request.getOrganizationId() != null && request.getOrganizationId() <= 0)) {
      return Response.status(Status.BAD_REQUEST).build();
    }
    var result =
        configurationWriteService.createConfigurationSet(
            request.getDeviceTypeId(),
            request.getDeviceFamilyId(),
            request.getOrganizationId(),
            ConfigSetScopeType.valueOf(request.getScopeType().name()),
            request.getDisplayName());
    return Response.status(Status.CREATED).entity(mapper.map(result)).build();
  }

  @Override
  public Response updateConfigurationSet(Long setId, UpdateConfigurationSetRequest request) {
    if (setId == null
        || setId <= 0
        || request == null
        || request.getDisplayName() == null
        || request.getDisplayName().isBlank()
        || request.getRecordVersion() == null
        || request.getRecordVersion() < 0) {
      return Response.status(Status.BAD_REQUEST).build();
    }
    var result =
        configurationWriteService.updateConfigurationSet(
            setId, request.getDisplayName(), request.getRecordVersion());
    return Response.ok(mapper.map(result)).build();
  }

  @Override
  public Response createDraftVersion(Long setId, CreateDraftVersionRequest request) {
    Long sourceVersionId = request == null ? null : request.getSourceVersionId();
    if (setId == null || setId <= 0 || (sourceVersionId != null && sourceVersionId <= 0)) {
      return Response.status(Status.BAD_REQUEST).build();
    }
    var instructions = request == null ? null : request.getStatusInstructions();
    var result = instructions == null
        ? configurationWriteService.createDraft(setId, sourceVersionId)
        : configurationWriteService.createDraft(setId, sourceVersionId, instructions);
    return Response.status(Status.CREATED).entity(mapper.map(result)).build();
  }

  @Override
  public Response deleteConfigurationSetDraftVersion(Long setId, Long versionId) {
    if (setId == null || setId <= 0 || versionId == null || versionId <= 0) {
      return Response.status(Status.BAD_REQUEST).build();
    }
    configurationWriteService.deleteDraft(setId, versionId);
    return Response.noContent().build();
  }
}