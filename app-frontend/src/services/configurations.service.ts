import { appServerApi } from './api';

export const { configurationSets, configurationVersions, configurationSections, configurationRules, rulesCatalog } = appServerApi;

type SectionDefinition = Omit<Awaited<ReturnType<typeof configurationVersions.listConfigurationVersionSectionDefinitions>>['data'][number], 'ruleType' | 'phaseType'> & {
  phaseType: 'SAFETY_CHECK' | 'INSPECTION' | 'ACTION';
};

export async function sectionDefinitions(versionId: number) {
  return (await configurationVersions.listConfigurationVersionSectionDefinitions(versionId)).data as unknown as SectionDefinition[];
}