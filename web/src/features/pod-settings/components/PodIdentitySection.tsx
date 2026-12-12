import { type FC, type ChangeEvent, useState, useCallback, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { AxiosError } from 'axios';
import { useIsMutating } from '@tanstack/react-query';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import CircularProgress from '@mui/material/CircularProgress';
import Typography from '@mui/material/Typography';

import { MainCard } from '@/components/atoms/MainCard';
import { Input } from '@/components/atoms/Input';
import { Button } from '@/components/atoms/Button';
import { Spinner } from '@/components/atoms/Spinner';
import { PodHeaderLockup } from '@/components/molecules/PodHeaderLockup';
import { useFeedback } from '@/shared/hooks/useFeedback';
import { podSettingsKeys, usePodSettings, useUpdatePodSettings } from '../hooks';
import { PodLogoUpload } from './PodLogoUpload';

// The preview's right column matches the artboard's fixed 392px rail
// (Main.dc.html), expressed as a theme spacing multiple (8px * 49) rather
// than a literal pixel value.
const PREVIEW_COLUMN_SPACING_UNITS = 49;

const NAME_MIN_LENGTH = 2;
const NAME_MAX_LENGTH = 100;

interface PodSettingsErrorBody {
  code?: string;
  message?: string;
}

/**
 * Pod Settings section that lets a pod chief rename the pod and set the
 * pod's own logo. The header preview is bound to the saved value from
 * usePodSettings, never the draft, so the client never composes
 * "Munserv Pod " + name itself (see domain/pod.md).
 */
export const PodIdentitySection: FC = () => {
  const { t } = useTranslation();
  const { data, isLoading } = usePodSettings();
  const updateSettings = useUpdatePodSettings();
  const { showFeedback } = useFeedback();

  const [name, setName] = useState('');
  const logoUploading = useIsMutating({ mutationKey: podSettingsKeys.logoUpload }) > 0;
  const initializedRef = useRef(false);

  useEffect(() => {
    if (data && !initializedRef.current) {
      setName(data.name);
      initializedRef.current = true;
    }
  }, [data]);

  const trimmedName = name.trim();
  const nameTooShort = trimmedName.length < NAME_MIN_LENGTH;
  const nameTooLong = trimmedName.length > NAME_MAX_LENGTH;
  const nameError = nameTooShort
    ? t('podSettings.identity.nameTooShort', 'Pod name must be at least 2 characters.')
    : nameTooLong
      ? t('podSettings.identity.nameTooLong', 'Pod name must be 100 characters or fewer.')
      : undefined;

  const serverErrorMessage =
    updateSettings.error instanceof AxiosError
      ? (updateSettings.error.response?.data as PodSettingsErrorBody | undefined)?.message
      : undefined;

  const handleNameChange = useCallback((event: ChangeEvent<HTMLInputElement>) => {
    setName(event.target.value);
  }, []);

  const isDirty = !!data && trimmedName !== data.name;

  const handleReset = useCallback(() => {
    if (!data) return;
    setName(data.name);
  }, [data]);

  const handleSave = useCallback(() => {
    // The logo is saved by its own upload, so Save only ever sends the name,
    // and only when it changed (see backend PodService on pod_name).
    const request = trimmedName !== data?.name ? { name: trimmedName } : {};

    updateSettings.mutate(request, {
      onSuccess: (response) => {
        setName(response.name);
        showFeedback({
          message: t('podSettings.identity.saved', 'Saved. The header now reads “{{displayName}}”.', {
            displayName: response.displayName,
          }),
          severity: 'success',
        });
      },
    });
  }, [trimmedName, data, updateSettings, showFeedback, t]);

  const saveDisabled = nameTooShort || nameTooLong || updateSettings.isPending || logoUploading;
  const resetDisabled = !isDirty || updateSettings.isPending || logoUploading;

  return (
    <MainCard title={t('podSettings.identity.title', 'Pod identity')}>
      {isLoading && (
        <Box sx={{ display: 'flex', justifyContent: 'center', py: 4 }}>
          <Spinner />
        </Box>
      )}

      {!isLoading && (
        <>
          {serverErrorMessage && (
            <Alert severity="error" sx={{ mb: 2.5 }}>
              {serverErrorMessage}
            </Alert>
          )}

          <Box sx={{ display: 'flex', gap: 3, alignItems: 'flex-start' }}>
            <Box sx={{ flex: '1 1 auto', minWidth: 0, display: 'flex', flexDirection: 'column', gap: 2.5 }}>
              <Input
                label={t('podSettings.identity.nameLabel', 'Pod name')}
                value={name}
                onChange={handleNameChange}
                error={nameError}
                helperText={
                  nameError ??
                  t(
                    'podSettings.identity.nameHelper',
                    'Between 2 and 100 characters. Administrators and members see this name.'
                  )
                }
              />
              <PodLogoUpload />
            </Box>

            <Box
              sx={{
                flexGrow: 0,
                flexShrink: 0,
                flexBasis: (theme) => theme.spacing(PREVIEW_COLUMN_SPACING_UNITS),
              }}
            >
              <Typography
                variant="caption"
                sx={{ fontWeight: 500, letterSpacing: '0.4px', color: 'text.secondary' }}
              >
                {t('podSettings.identity.displayNamePreview', 'Header preview')}
              </Typography>
              <Box
                sx={{
                  mt: 1,
                  p: 2,
                  bgcolor: 'tertiaryLight',
                  border: 1,
                  borderColor: 'divider',
                  borderRadius: 2,
                }}
              >
                <Box
                  sx={{
                    display: 'flex',
                    alignItems: 'center',
                    px: 2,
                    py: 1.5,
                    bgcolor: 'background.paper',
                    borderRadius: 0.5,
                  }}
                >
                  <Box
                    component="img"
                    src="/assets/app-mark.png"
                    alt={t('common.appName', 'MunServ Admin')}
                    sx={{ height: 32, width: 32, borderRadius: 0.25 }}
                  />
                  <PodHeaderLockup displayName={data?.displayName ?? ''} logoUrl={data?.logoUrl} />
                </Box>
              </Box>
              <Typography
                variant="caption"
                sx={{ mt: 1, display: 'block', letterSpacing: '0.4px', color: 'text.secondary' }}
              >
                {t(
                  'podSettings.identity.previewHint',
                  'Everyone in this pod sees this in the portal header. It updates once the change is saved.'
                )}
              </Typography>
            </Box>
          </Box>

          <Box sx={{ display: 'flex', justifyContent: 'flex-end', gap: 1.5, mt: 2.5 }}>
            <Button variant="secondary" disabled={resetDisabled} onClick={handleReset}>
              {t('podSettings.identity.reset', 'Reset')}
            </Button>
            <Button
              variant="primary"
              disabled={saveDisabled}
              onClick={handleSave}
              startIcon={
                updateSettings.isPending ? <CircularProgress size={16} color="inherit" /> : undefined
              }
            >
              {t('podSettings.identity.save', 'Save changes')}
            </Button>
          </Box>
        </>
      )}
    </MainCard>
  );
};
