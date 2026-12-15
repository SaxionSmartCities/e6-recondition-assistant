import { appServerApi } from './api';
import type { PublishConfigurationRequest, UpdateVersionSettingsRequest } from '@api/model';

export const { configurationSets, configurationVersions, rulesCatalog, riskManagement } = appServerApi;

export async function publicationImpact(versionId: number) {
  return (await appServerApi.configurationVersions.getPublicationImpact(versionId)).data;
}

export async function publishVersion(
  setId: number,
  versionId: number,
  request: PublishConfigurationRequest,
) {
  await appServerApi.configurationSets.publishConfigurationVersion(setId, versionId, request);
}

export async function updateVersionSettings(
  versionId: number,
  request: UpdateVersionSettingsRequest,
) {
  return (
    await appServerApi.configurationVersions.updateConfigurationVersionSettings(versionId, request)
  ).data;
}

export async function sectionDefinitions(versionId: number) {
  return (
    await appServerApi.configurationVersions.listConfigurationVersionSectionDefinitions(versionId)
  ).data;
}

export async function deleteDraftVersion(versionId: number, setId?: number) {
  if (setId != null) {
    await appServerApi.configurationSets.deleteConfigurationSetDraftVersion(setId, versionId);
  } else {
    await appServerApi.configurationVersions.deleteConfigurationVersion(versionId);
  }
}
