import { type FC, type ChangeEvent, useState, useCallback, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { isAxiosError } from 'axios';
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
const PROGRESS_SIZE_PX = 16;

interface UploadErrorBody {
  message?: string;
}

function isAcceptedType(type: string): boolean {
  return (ACCEPTED_LOGO_TYPES as readonly string[]).includes(type);
}

/**
 * The pod logo control in the identity card: a preview of the saved logo and
 * a button that opens a hidden file input. Picking a valid file uploads it and
 * saves the returned URL in one step (see useUploadPodLogo).
 */
export const PodLogoUpload: FC = () => {
  const { t } = useTranslation();
  const { data } = usePodSettings();
  const upload = useUploadPodLogo();
  const { showFeedback } = useFeedback();
  const inputRef = useRef<HTMLInputElement>(null);
  const [fileName, setFileName] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const logoUrl = data?.logoUrl ?? null;
  const isPending = upload.isPending;

  const handleChoose = useCallback(() => {
    inputRef.current?.click();
  }, []);

  const handleChange = useCallback(
    (event: ChangeEvent<HTMLInputElement>) => {
      const input = event.target;
      const file = input.files?.[0];
      // Clear the value so the same file can be picked again after a failure.
      input.value = '';
      if (!file) return;

      setFileName(file.name);

      if (!isAcceptedType(file.type)) {
        setErrorMessage(t('podSettings.logo.invalidType', 'That file is not an image. Choose a JPEG, PNG or WebP.'));
        return;
      }
      if (file.size > MAX_LOGO_BYTES) {
        setErrorMessage(t('podSettings.logo.tooLarge', 'That image is larger than 5MB. Choose a smaller one.'));
        return;
      }

      setErrorMessage(null);
      upload.mutate(file, {
        onSuccess: () => {
          showFeedback({ message: t('podSettings.logo.saved', 'Logo updated. Everyone in this pod sees it now.'), severity: 'success' });
        },
        onError: (error: unknown) => {
          const serverMessage = isAxiosError<UploadErrorBody>(error)
            ? error.response?.data?.message
            : undefined;
          setErrorMessage(serverMessage ?? t('podSettings.logo.uploadFailed', 'The logo could not be uploaded. The current logo is unchanged.'));
        },
      });
    },
    [upload, showFeedback, t]
  );

  const buttonLabel = isPending
    ? t('podSettings.logo.uploading', 'Uploading…')
    : logoUrl
      ? t('podSettings.logo.replace', 'Replace logo')
      : t('podSettings.logo.choose', 'Choose an image');

  return (
    <Box>
      <Typography
        variant="caption"
        sx={{ fontWeight: 500, letterSpacing: '0.4px', color: 'text.secondary' }}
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
            borderRadius: 2,
            bgcolor: 'tertiaryLight',
            overflow: 'hidden',
          })}
        >
          {logoUrl && (
            <Box
              component="img"
              src={logoUrl}
              alt={t('podSettings.logo.alt', 'Pod logo')}
              sx={{ width: '100%', height: '100%', objectFit: 'contain' }}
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
                  <CircularProgress size={PROGRESS_SIZE_PX} color="inherit" />
                ) : (
                  <UploadIcon />
                )
              }
            >
              {buttonLabel}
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
          {!logoUrl && !errorMessage && (
            <Typography variant="caption" sx={{ letterSpacing: '0.4px', color: 'text.secondary' }}>
              {t('podSettings.logo.none', 'No logo yet. The header shows the Munserv mark on its own.')}
            </Typography>
          )}
        </Box>
      </Box>
      <Box
        component="input"
        ref={inputRef}
        type="file"
        accept={ACCEPTED_LOGO_TYPES.join(',')}
        onChange={handleChange}
        sx={{ display: 'none' }}
      />
    </Box>
  );
};
