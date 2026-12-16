import { useCallback, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  Alert,
  Badge,
  Breadcrumbs,
  Button,
  Container,
  Group,
  Modal,
  Stack,
  Table,
  Text,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import { useAuth } from '../../../context/useAuth';
import { configurationSets, deleteDraftVersion } from '../../../services/configurations.service';
import { useRequest } from '../hooks/useRequest';
import { useCapabilities } from '../hooks/useCapabilities';
import { errorKey, Message } from '../utils/errorHandling';
import { RenameSetSection } from './components/RenameSetSection';
import { CreateDraftSection } from './components/CreateDraftSection';

export function VersionsPage() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { setId } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [isRenameDirty, setIsRenameDirty] = useState(false);
  const [renameConflict, setRenameConflict] = useState(false);
  const [renameReview, setRenameReview] = useState(false);
  const [draftToDelete, setDraftToDelete] = useState<{ id: number; versionNumber: number } | null>(
    null,
  );
  const [deletingDraft, setDeletingDraft] = useState(false);
  const load = useCallback(async () => {
    const [sets, versions] = await Promise.all([
      configurationSets.listConfigurationSets(),
      configurationSets.listConfigurationVersions(Number(setId)),
    ]);
    const set = sets.data.find((item) => item.id === Number(setId));
    if (!set) throw new Error('missing');
    return { set, versions: versions.data };
  }, [setId]);
  const result = useRequest(load, !!user && !!setId);
  const writable = capabilities.canWriteSet(result.data?.set);

  async function create(
    sourceVersionId: string | null,
    activeInstructions: Record<string, string>,
  ) {
    try {
      const response = await configurationSets.createDraftVersion(
        Number(setId),
        sourceVersionId || Object.keys(activeInstructions).length > 0
          ? {
              ...(sourceVersionId ? { sourceVersionId: Number(sourceVersionId) } : {}),
              ...(Object.keys(activeInstructions).length > 0
                ? { statusInstructions: activeInstructions }
                : {}),
            }
          : {},
      );
      navigate(
        `/configurations/versions/${response.data.id}/edit${params.toString() ? `?${params}` : ''}`,
      );
    } catch (e) {
      result.setError(e);
    }
  }

  async function handleDeleteDraft() {
    if (!draftToDelete) return;
    setDeletingDraft(true);
    try {
      await deleteDraftVersion(draftToDelete.id, Number(setId));
      toast.success(t('configuration.draftDeleted', 'Draft configuration deleted successfully.'));
      setDraftToDelete(null);
      if (result.data?.versions && result.data.versions.length <= 1) {
        navigate(`/configurations${params.toString() ? `?${params}` : ''}`);
      } else {
        await result.reload();
      }
    } catch (e) {
      result.setError(e);
      setDraftToDelete(null);
    } finally {
      setDeletingDraft(false);
    }
  }

  async function rename(newName: string) {
    if (!result.data?.set) return;
    const currentSet = result.data.set;
    try {
      await configurationSets.updateConfigurationSet(currentSet.id, {
        displayName: newName,
        recordVersion: currentSet.recordVersion,
      });
      await result.reload();
    } catch (e) {
      result.setError(e);
      if (errorKey(e) === 'conflict') {
        setRenameConflict(true);
        setRenameReview(false);
      }
    }
  }
  return (
    <Container size="md" ml={0} py="xl">
      <Stack>
        <Breadcrumbs>
          <Link to={`/configurations${params.toString() ? `?${params}` : ''}`}>
            {t('configuration.title')}
          </Link>
          {result.data && <Text>{result.data.set.displayName}</Text>}
        </Breadcrumbs>
        <Group align="center">
          <Title>{result.data?.set.displayName ?? t('configuration.versions')}</Title>
          {result.data &&
            (result.data.set.deviceFamilyId != null ? (
              <Badge color="indigo">{t('configuration.familySet')}</Badge>
            ) : (
              <Badge color="teal">{t('configuration.typeSet')}</Badge>
            ))}
        </Group>
        {result.loading && <Text>{t('busy')}</Text>}
        <Message
          error={result.error}
          retry={() =>
            void result.reload().then((ok) => {
              if (ok && renameConflict) setRenameReview(true);
            })
          }
        />
        {renameConflict && renameReview && (
          <Alert color="yellow">
            <Text>
              {t('configuration.latestName')}: {result.data?.set.displayName}
            </Text>
            <Button onClick={() => setRenameConflict(false)}>
              {t('configuration.confirmOverwrite')}
            </Button>
          </Alert>
        )}
        {result.data && (
          <>
            <Text>{result.data.set.scopeType}</Text>
            {writable && (
              <RenameSetSection
                set={result.data.set}
                renameConflict={renameConflict}
                onRename={rename}
                onDirtyChange={setIsRenameDirty}
              />
            )}
            {result.data.versions.length === 0 && <Text>{t('configuration.emptyVersions')}</Text>}
            {result.data.versions.length > 0 && (
              <Table.ScrollContainer minWidth={350}>
                <Table>
                  <Table.Thead>
                    <Table.Tr>
                      <Table.Th>{t('configuration.version')}</Table.Th>
                      <Table.Th>{t('configuration.status')}</Table.Th>
                      {writable && <Table.Th>{t('configuration.actions', 'Actions')}</Table.Th>}
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {result.data.versions.map((v) => (
                      <Table.Tr key={v.id}>
                        <Table.Td>
                          <Link
                            to={`/configurations/versions/${v.id}${params.toString() ? `?${params}` : ''}`}
                          >
                            #{v.versionNumber}
                          </Link>
                        </Table.Td>
                        <Table.Td>
                          <Badge>{v.status}</Badge>
                        </Table.Td>
                        {writable && (
                          <Table.Td>
                            {v.status === 'DRAFT' && (
                              <Button
                                size="xs"
                                color="red"
                                variant="subtle"
                                onClick={() => setDraftToDelete(v)}
                              >
                                {t('configuration.deleteDraft', 'Delete draft')}
                              </Button>
                            )}
                          </Table.Td>
                        )}
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </Table.ScrollContainer>
            )}
            {writable && (
              <CreateDraftSection
                versions={result.data.versions}
                disabled={isRenameDirty}
                onCreate={create}
              />
            )}
            <Modal
              opened={draftToDelete != null}
              onClose={() => setDraftToDelete(null)}
              title={t('configuration.deleteDraftTitle', 'Delete Draft Configuration')}
              centered
            >
              <Stack gap="md">
                <Text size="sm">
                  {t(
                    'configuration.deleteDraftConfirm',
                    'Are you sure you want to delete this draft configuration version? All uncommitted sections and rule changes in this draft will be permanently removed. This action cannot be undone.',
                  )}
                </Text>
                <Group justify="flex-end" gap="sm">
                  <Button
                    variant="default"
                    onClick={() => setDraftToDelete(null)}
                    disabled={deletingDraft}
                  >
                    {t('cancel', 'Cancel')}
                  </Button>
                  <Button
                    color="red"
                    loading={deletingDraft}
                    onClick={() => void handleDeleteDraft()}
                  >
                    {t('delete', 'Delete')}
                  </Button>
                </Group>
              </Stack>
            </Modal>
          </>
        )}
      </Stack>
    </Container>
  );
}
