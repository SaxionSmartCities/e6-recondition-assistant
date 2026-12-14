import { useCallback } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import {
  Badge,
  Breadcrumbs,
  Button,
  Container,
  Grid,
  Group,
  Stack,
  Text,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../context/useAuth';
import { configurationSets, configurationVersions } from '../../services/configurations.service';
import { useRequest } from './useRequest';
import { Message, useCapabilities } from './configurationShared';
import { PublicationReview } from './PublicationReview';
import { VersionSettingsCard } from './VersionSettingsCard';

export function VersionPage() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { versionId } = useParams();
  const [params, setParams] = useSearchParams();
  const load = useCallback(async () => {
    const version = (await configurationVersions.getConfigurationVersion(Number(versionId))).data;
    const sets = (await configurationSets.listConfigurationSets()).data;
    return { version, set: sets.find((s) => s.id === version.configurationSetId) };
  }, [versionId]);
  const result = useRequest(load, !!user && !!versionId);
  const query = params.toString() ? `?${params}` : '';
  const selected = result.data?.version.sections.find(
    (s) => String(s.id) === params.get('section'),
  );
  const writable =
    result.data?.version.status === 'DRAFT' && capabilities.canWriteSet(result.data.set);
  function selectSection(id: number) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      next.set('section', String(id));
      return next;
    });
  }
  return (
    <Container size="xl" py="xl">
      <Stack>
        <Breadcrumbs>
          <Link to={`/configurations${query}`}>{t('configuration.title')}</Link>
          {result.data?.set && (
            <Link to={`/configurations/sets/${result.data.set.id}${query}`}>
              {result.data.set.displayName}
            </Link>
          )}
          {result.data && (
            <Text>
              {t('configuration.version')} {result.data.version.versionNumber}
            </Text>
          )}
        </Breadcrumbs>
        {result.data && (
          <Link to={`/configurations/sets/${result.data.version.configurationSetId}${query}`}>
            {t('configuration.backVersions')}
          </Link>
        )}
        <Group align="center">
          <Title>
            {t('configuration.version')} {result.data?.version.versionNumber}
          </Title>
          {result.data?.set &&
            (result.data.set.deviceFamilyId != null ? (
              <Badge color="indigo">{t('configuration.familySet')}</Badge>
            ) : (
              <Badge color="teal">{t('configuration.typeSet')}</Badge>
            ))}
        </Group>
        {result.loading && <Text>{t('busy')}</Text>}
        <Message error={result.error} retry={() => void result.reload()} />
        {result.data && (
          <>
            <Group>
              <Badge>{result.data.version.status}</Badge>
              <Text>{t('configuration.readOnly')}</Text>
              {writable && (
                <Button component={Link} to={`/configurations/versions/${versionId}/edit${query}`}>
                  {t('configuration.editable')}
                </Button>
              )}
            </Group>
            {writable && (
              <PublicationReview
                key={result.data.version.id}
                setId={result.data.version.configurationSetId}
                versionId={result.data.version.id}
                onPublished={() => void result.reload()}
              />
            )}
            {result.data.version.metadata?.statusInstructions &&
              typeof result.data.version.metadata.statusInstructions === 'object' &&
              Object.keys(result.data.version.metadata.statusInstructions).length > 0 && (
                <Stack gap="xs">
                  <Title order={3}>{t('configuration.statusInstructions')}</Title>
                  {Object.entries(
                    result.data.version.metadata.statusInstructions as Record<string, string>,
                  ).map(([st, text]) => (
                    <Text key={st}>
                      <Text span fw={600}>
                        {st}:
                      </Text>{' '}
                      {text}
                    </Text>
                  ))}
                </Stack>
              )}
            {result.data.set && (
              <VersionSettingsCard
                version={result.data.version}
                set={result.data.set}
                writable={writable}
                onUpdated={() => void result.reload()}
              />
            )}
            {result.data.version.sections.length === 0 ? (
              <Text>{t('configuration.emptySections')}</Text>
            ) : (
              <Grid>
                <Grid.Col span={{ base: 12, md: 4 }}>
                  <Stack>
                    <Title order={2}>{t('configuration.sections')}</Title>
                    {[...result.data.version.sections]
                      .sort((a, b) => a.sortOrder - b.sortOrder)
                      .map((section) => (
                        <Button
                          key={section.id}
                          variant={selected?.id === section.id ? 'filled' : 'light'}
                          aria-pressed={selected?.id === section.id}
                          onClick={() => selectSection(section.id)}
                        >
                          {section.sortOrder}. {section.sectionDefinitionKey}
                        </Button>
                      ))}
                  </Stack>
                </Grid.Col>
                <Grid.Col span={{ base: 12, md: 8 }}>
                  <Stack>
                    {!selected ? (
                      <Text>{t('configuration.selectSection')}</Text>
                    ) : (
                      <>
                        <Title order={2}>{selected.sectionDefinitionKey}</Title>
                        <Text>
                          {t('configuration.order')}: {selected.sortOrder}
                        </Text>
                        <Text>
                          {t('configuration.required')}:{' '}
                          {t(selected.required ? 'configuration.yes' : 'configuration.no')}
                        </Text>
                        <Text>
                          {t('configuration.mode')}: {selected.overrideMode}
                        </Text>
                        {(selected.scoreLowerCutoff != null ||
                          selected.scoreUpperCutoff != null) && (
                          <Text>
                            {t('configuration.scoreCutoffs')}: {selected.scoreLowerCutoff ?? '—'} –{' '}
                            {selected.scoreUpperCutoff ?? '—'}
                          </Text>
                        )}
                        {selected.scrapOnAllScoredRulesFail != null && (
                          <Text>
                            {t('configuration.scrapOnAllScoredRulesFail')}:{' '}
                            {t(
                              selected.scrapOnAllScoredRulesFail
                                ? 'configuration.yes'
                                : 'configuration.no',
                            )}
                          </Text>
                        )}
                        <Title order={3}>{t('configuration.rules')}</Title>
                        {selected.rules.length === 0 && (
                          <Text>{t('configuration.emptyRules')}</Text>
                        )}
                        {selected.rules.map(({ rule: item, scoreWeight }) => (
                          <Stack key={item.id} gap={0}>
                            <Text fw={600}>
                              {item.displayName} ({item.ruleKey})
                            </Text>
                            <Text>
                              {item.ruleType}
                              {scoreWeight != null
                                ? ` — ${t('configuration.ruleWeight', { weight: scoreWeight })}`
                                : ''}
                            </Text>
                            {item.description && <Text>{item.description}</Text>}
                            {item.scrapOnFailure && (
                              <Text>
                                {t('configuration.scrapOnFailure')}: {t('configuration.yes')}
                              </Text>
                            )}
                            {item.handlingInstructions && (
                              <Text>
                                {t('configuration.handlingInstructions')}:{' '}
                                {item.handlingInstructions}
                              </Text>
                            )}
                            {item.hazardousAnswer && (
                              <Text>
                                {t('configuration.hazardousAnswer')}: {item.hazardousAnswer}
                              </Text>
                            )}
                            {item.safetyPriority && (
                              <Text>
                                {t('configuration.safetyPriority')}: {item.safetyPriority}
                              </Text>
                            )}
                            {item.photoRequired && (
                              <Text>
                                {t('configuration.photoRequired')}: {t('configuration.yes')}
                              </Text>
                            )}
                            {item.fixable && (
                              <Text>
                                {t('configuration.fixable')}: {t('configuration.yes')}
                                {item.correctiveAction ? ` (${item.correctiveAction})` : ''}
                              </Text>
                            )}
                          </Stack>
                        ))}
                      </>
                    )}
                  </Stack>
                </Grid.Col>
              </Grid>
            )}
          </>
        )}
      </Stack>
    </Container>
  );
}
