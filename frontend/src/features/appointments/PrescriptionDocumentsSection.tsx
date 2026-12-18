import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Stack,
  Typography
} from '@mui/material';
import {
  Description as PrescriptionIcon,
  Download as DownloadIcon,
  UploadFile as UploadFileIcon
} from '@mui/icons-material';
import {
  prescriptionDocumentService,
  type PrescriptionDocument
} from '../../services/prescriptionDocumentService';
import type { AppointmentStatus } from '../../services/appointmentService';
import type { UserRole } from '../../types/auth';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';

interface PrescriptionDocumentsSectionProps {
  appointmentId: number;
  role?: UserRole;
  status: AppointmentStatus;
}

const MAX_FILE_BYTES = 10 * 1024 * 1024;
const ALLOWED_TYPES = new Set(['application/pdf', 'image/jpeg', 'image/png']);

const formatFileSize = (bytes: number): string => {
  if (!Number.isFinite(bytes) || bytes <= 0) return '—';
  if (bytes < 1024) return `${bytes} بایت`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} کیلوبایت`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} مگابایت`;
};

const mimeLabel = (mimeType: string): string => {
  if (mimeType === 'application/pdf') return 'PDF';
  if (mimeType === 'image/jpeg') return 'JPEG';
  if (mimeType === 'image/png') return 'PNG';
  return mimeType;
};

export default function PrescriptionDocumentsSection({
  appointmentId,
  role,
  status
}: PrescriptionDocumentsSectionProps) {
  const canUseSection = role === 'PATIENT' || role === 'DOCTOR';
  const [documents, setDocuments] = useState<PrescriptionDocument[]>([]);
  const [loading, setLoading] = useState(canUseSection);
  const [error, setError] = useState('');
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState('');
  const [success, setSuccess] = useState('');
  const [downloadingId, setDownloadingId] = useState<number | null>(null);
  const [downloadError, setDownloadError] = useState('');
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const mountedRef = useRef(true);

  const canUpload = role === 'DOCTOR' && status === 'COMPLETED';

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadDocuments = useCallback(async () => {
    if (!canUseSection) {
      setDocuments([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const data = await prescriptionDocumentService.listByAppointment(appointmentId);
      if (!mountedRef.current) return;
      setDocuments(Array.isArray(data) ? data : []);
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      setDocuments([]);
      setError(extractErrorMessage(err, 'خطا در دریافت نسخه‌های پزشکی.'));
    } finally {
      if (mountedRef.current) setLoading(false);
    }
  }, [appointmentId, canUseSection]);

  useEffect(() => {
    setDocuments([]);
    setSelectedFile(null);
    setUploadError('');
    setSuccess('');
    setDownloadError('');
    setDownloadingId(null);
    void loadDocuments();
  }, [appointmentId, loadDocuments]);

  if (!canUseSection) {
    return null;
  }

  const handleFileChange = (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0] ?? null;
    setSelectedFile(file);
    setUploadError('');
    setSuccess('');
  };

  const handleUpload = async () => {
    if (!selectedFile || uploading) return;
    setUploadError('');
    setSuccess('');
    if (!ALLOWED_TYPES.has(selectedFile.type)) {
      setUploadError('فقط فایل‌های PDF، JPEG و PNG مجاز هستند.');
      return;
    }
    if (selectedFile.size <= 0) {
      setUploadError('فایل انتخاب‌شده خالی است.');
      return;
    }
    if (selectedFile.size > MAX_FILE_BYTES) {
      setUploadError('حجم فایل نباید بیشتر از ۱۰ مگابایت باشد.');
      return;
    }
    setUploading(true);
    try {
      const created = await prescriptionDocumentService.upload(appointmentId, selectedFile);
      if (!mountedRef.current) return;
      setDocuments((current) => [
        ...current.filter((item) => item.id !== created.id),
        created
      ]);
      setSuccess('نسخه با موفقیت بارگذاری شد.');
      setSelectedFile(null);
      if (fileInputRef.current) fileInputRef.current.value = '';
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      setUploadError(extractErrorMessage(err, 'خطا در بارگذاری نسخه.'));
    } finally {
      if (mountedRef.current) setUploading(false);
    }
  };

  const handleDownload = async (document: PrescriptionDocument) => {
    if (downloadingId !== null) return;
    setDownloadError('');
    setDownloadingId(document.id);
    try {
      const downloaded = await prescriptionDocumentService.downloadDocument(document.id);
      if (!mountedRef.current) return;
      const url = URL.createObjectURL(downloaded.blob);
      const link = window.document.createElement('a');
      link.href = url;
      link.download = downloaded.fileName || document.fileName;
      link.rel = 'noopener';
      window.document.body.appendChild(link);
      link.click();
      link.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 0);
    } catch (err: unknown) {
      if (!mountedRef.current) return;
      setDownloadError(extractErrorMessage(err, 'خطا در دریافت فایل نسخه.'));
    } finally {
      if (mountedRef.current) setDownloadingId(null);
    }
  };

  return (
    <Card data-testid="prescription-documents-card">
      <CardContent>
        <Stack spacing={2}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <PrescriptionIcon color="primary" />
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              نسخه‌های پزشکی
            </Typography>
          </Stack>

          <Typography variant="body2" color="text.secondary">
            نسخه‌ها فقط برای بیمار و پزشک تعیین‌شده این نوبت قابل مشاهده و دریافت است.
          </Typography>

          {success && (
            <Alert severity="success" role="status" onClose={() => setSuccess('')}>
              {success}
            </Alert>
          )}
          {uploadError && (
            <Alert severity="error" role="alert" onClose={() => setUploadError('')}>
              {uploadError}
            </Alert>
          )}
          {downloadError && (
            <Alert severity="error" role="alert" onClose={() => setDownloadError('')}>
              {downloadError}
            </Alert>
          )}

          {canUpload && (
            <Box
              data-testid="prescription-upload-area"
              sx={{
                p: 2,
                borderRadius: 2,
                border: '1px dashed',
                borderColor: 'divider'
              }}
            >
              <Stack spacing={1.5}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                  بارگذاری نسخه برای نوبت تکمیل‌شده
                </Typography>
                <Typography variant="caption" color="text.secondary">
                  فایل PDF، JPEG یا PNG تا حداکثر ۱۰ مگابایت مجاز است.
                </Typography>
                <input
                  ref={fileInputRef}
                  type="file"
                  data-testid="prescription-upload-input"
                  aria-label="انتخاب فایل نسخه"
                  accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
                  onChange={handleFileChange}
                />
                {selectedFile && (
                  <Typography variant="body2" data-testid="selected-prescription-name">
                    {selectedFile.name}
                  </Typography>
                )}
                <Box>
                  <Button
                    variant="contained"
                    startIcon={<UploadFileIcon />}
                    onClick={() => void handleUpload()}
                    disabled={!selectedFile || uploading}
                  >
                    {uploading ? 'در حال بارگذاری...' : 'بارگذاری نسخه'}
                  </Button>
                </Box>
              </Stack>
            </Box>
          )}

          {loading && (
            <Typography variant="body2" color="text.secondary" data-testid="prescriptions-loading">
              در حال دریافت نسخه‌های پزشکی...
            </Typography>
          )}

          {!loading && error && (
            <Alert
              severity="warning"
              data-testid="prescriptions-error"
              action={
                <Button color="inherit" size="small" onClick={() => void loadDocuments()}>
                  تلاش مجدد
                </Button>
              }
            >
              {error}
            </Alert>
          )}

          {!loading && !error && documents.length === 0 && (
            <Typography
              variant="body2"
              color="text.secondary"
              data-testid="prescriptions-empty"
            >
              هنوز نسخه‌ای برای این نوبت بارگذاری نشده است.
            </Typography>
          )}

          {!loading && !error && documents.length > 0 && (
            <Stack spacing={1.5}>
              {documents.map((document) => (
                <Box
                  key={document.id}
                  data-testid={`prescription-item-${document.id}`}
                  sx={{
                    p: 1.5,
                    borderRadius: 2,
                    border: '1px solid',
                    borderColor: 'divider',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    gap: 1.5,
                    flexWrap: 'wrap'
                  }}
                >
                  <Stack spacing={0.5}>
                    <Typography variant="body1" sx={{ fontWeight: 700 }}>
                      {document.fileName}
                    </Typography>
                    <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                      <Chip
                        size="small"
                        label={mimeLabel(document.mimeType)}
                        variant="outlined"
                      />
                      <Typography variant="caption" color="text.secondary">
                        {formatFileSize(document.fileSize)}
                      </Typography>
                    </Stack>
                    {document.uploadedAt && (
                      <Typography variant="caption" color="text.secondary">
                        زمان بارگذاری: {formatDateTime(document.uploadedAt)}
                      </Typography>
                    )}
                  </Stack>
                  <Button
                    variant="outlined"
                    size="small"
                    startIcon={<DownloadIcon />}
                    onClick={() => void handleDownload(document)}
                    disabled={downloadingId !== null}
                  >
                    {downloadingId === document.id ? 'در حال دریافت...' : 'دریافت فایل'}
                  </Button>
                </Box>
              ))}
            </Stack>
          )}
        </Stack>
      </CardContent>
    </Card>
  );
}
