import { type FC, type ChangeEvent, useCallback, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { AxiosError } from 'axios';
import Box from '@mui/material/Box';
import CircularProgress from '@mui/material/CircularProgress';
import Typography from '@mui/material/Typography';
import UploadIcon from '@mui/icons-material/Upload';

import { Button } from '@/components/atoms/Button';
import { useFeedback } from '@/shared/hooks/useFeedback';
import { usePodSettings, useUploadPodLogo } from '../hooks';

const ACCEPTED_LOGO_TYPES = ['image/jpeg', 'image/png', 'image/webp'] as const;
const MAX_LOGO_BYTES = 5 * 1024 * 1024;
const PREVIEW_SIZE_PX = 56;
const LOGO_SIZE_PX = 48;
const SPINNER_SIZE_PX = 16;

interface UploadErrorBody {
  code?: string;
  message?: string;
}

function isAcceptedType(type: string): boolean {
  return (ACCEPTED_LOGO_TYPES as readonly string[]).includes(type);
}

/**
 * File picker for the pod logo. Uploading is saving: the mutation posts the
 * file, then persists the returned URL, so the identity card and the portal
 * header update from the same cache entry. A rejected or failed upload shows
 * inline and never clears the current logo.
 */
export const PodLogoUpload: FC = () => {
  const { t } = useTranslation();
  const { data } = usePodSettings();
  const uploadLogo = useUploadPodLogo();
  const { showFeedback } = useFeedback();
  const inputRef = useRef<HTMLInputElement>(null);

  const [fileName, setFileName] = useState<string | null>(null);
  const [rejection, setRejection] = useState<string | null>(null);

  const logoUrl = data?.logoUrl ?? null;
  const isPending = uploadLogo.isPending;

  const serverMessage =
    uploadLogo.error instanceof AxiosError
      ? (uploadLogo.error.response?.data as UploadErrorBody | undefined)?.message
      : undefined;
  const errorMessage =
    rejection ??
    (uploadLogo.isError ? (serverMessage ??
        t('podSettings.logo.uploadFailed', 'The logo could not be uploaded. The current logo is unchanged.')) : null);

  const handleChoose = useCallback(() => {
    inputRef.current?.click();
  }, []);

  const handleFileChange = useCallback(
    (event: ChangeEvent<HTMLInputElement>) => {
      const input = event.target;
      const file = input.files?.[0];
      // Clear the value so choosing the same file again fires another change.
      input.value = '';
      if (!file) return;

      setFileName(file.name);
      uploadLogo.reset();

      if (!isAcceptedType(file.type)) {
        setRejection(
          t('podSettings.logo.invalidType', 'That file is not an image. Choose a JPEG, PNG or WebP.')
        );
        return;
      }
      if (file.size > MAX_LOGO_BYTES) {
        setRejection(
          t('podSettings.logo.tooLarge', 'That image is larger than 5MB. Choose a smaller one.')
        );
        return;
      }

      setRejection(null);
      uploadLogo.mutate(file, {
        onSuccess: () => {
          showFeedback({
            message: t('podSettings.logo.saved', 'Logo updated. Everyone in this pod sees it now.'),
            severity: 'success',
          });
        },
      });
    },
    [uploadLogo, showFeedback, t]
  );

  return (
    <Box>
      <Typography
        variant="caption"
        sx={{ display: 'block', fontWeight: 500, letterSpacing: '0.4px', color: 'text.secondary' }}
      >
        {t('podSettings.logo.title', 'Pod logo')}
      </Typography>
      <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 2, mt: 1 }}>
        <Box
          sx={(theme) => ({
            width: theme.spacing(PREVIEW_SIZE_PX / 8),
            height: theme.spacing(PREVIEW_SIZE_PX / 8),
            flex: '0 0 auto',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            border: 1,
            borderColor: 'divider',
            borderRadius: 1,
            bgcolor: 'tertiaryLight',
            overflow: 'hidden',
          })}
        >
          {logoUrl && (
            <Box
              component="img"
              src={logoUrl}
              alt={t('podSettings.logo.alt', 'Pod logo')}
              sx={(theme) => ({
                width: theme.spacing(LOGO_SIZE_PX / 8),
                height: theme.spacing(LOGO_SIZE_PX / 8),
                objectFit: 'contain',
              })}
            />
          )}
        </Box>
        <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.75, minWidth: 0 }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, minWidth: 0 }}>
            <Button
              variant="secondary"
              disabled={isPending}
              onClick={handleChoose}
              startIcon={
                isPending ? (
                  <CircularProgress size={SPINNER_SIZE_PX} color="inherit" />
                ) : (
                  <UploadIcon />
                )
              }
            >
              {isPending
                ? t('podSettings.logo.uploading', 'Uploading…')
                : logoUrl
                  ? t('podSettings.logo.replace', 'Replace logo')
                  : t('podSettings.logo.choose', 'Choose an image')}
            </Button>
            {fileName && (
              <Typography
                variant="body2"
                noWrap
                sx={{ minWidth: 0, color: 'text.secondary' }}
              >
                {fileName}
              </Typography>
            )}
          </Box>
          <Typography
            variant="caption"
            sx={{
              letterSpacing: '0.4px',
              color: errorMessage ? 'error.main' : 'text.secondary',
            }}
          >
            {errorMessage ?? t('podSettings.logo.hint', 'JPEG, PNG or WebP, up to 5MB.')}
          </Typography>
          {!logoUrl && (
            <Typography
              variant="caption"
              sx={{ letterSpacing: '0.4px', color: 'text.secondary' }}
            >
              {t(
                'podSettings.logo.none',
                'No logo yet. The header shows the Munserv mark on its own.'
              )}
            </Typography>
          )}
        </Box>
      </Box>
      <Box
        component="input"
        ref={inputRef}
        type="file"
        accept={ACCEPTED_LOGO_TYPES.join(',')}
        onChange={handleFileChange}
        tabIndex={-1}
        aria-hidden="true"
        sx={{ display: 'none' }}
      />
    </Box>
  );
};
