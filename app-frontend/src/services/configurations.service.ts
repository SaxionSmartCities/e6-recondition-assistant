import { appServerApi } from './api';

export const { configurationSets, configurationVersions, configurationSections, configurationRules, rulesCatalog } = appServerApi;

export async function sectionDefinitions(versionId: number) {
  return (await configurationVersions.listConfigurationVersionSectionDefinitions(versionId)).data;
}