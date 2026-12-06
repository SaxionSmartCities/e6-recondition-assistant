import { appServerApi } from './api';
import type { PublishConfigurationRequest } from '@api/model';

export const { configurationSets, configurationVersions, configurationSections, configurationRules, rulesCatalog } = appServerApi;

export async function publicationImpact(versionId: number) {
  return (await configurationVersions.getPublicationImpact(versionId)).data;
}

export async function publishVersion(setId: number, versionId: number, request: PublishConfigurationRequest) {
  await configurationSets.publishConfigurationVersion(setId, versionId, request);
}

type SectionDefinition = Omit<Awaited<ReturnType<typeof configurationVersions.listConfigurationVersionSectionDefinitions>>['data'][number], 'ruleType' | 'phaseType'> & {
  phaseType: 'SAFETY_CHECK' | 'INSPECTION' | 'ACTION';
};

export async function sectionDefinitions(versionId: number) {
  return (await configurationVersions.listConfigurationVersionSectionDefinitions(versionId)).data as unknown as SectionDefinition[];
}