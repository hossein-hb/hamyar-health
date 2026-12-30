import React, { useCallback, useEffect, useState } from 'react';
import {
  Box,
  Card,
  CardContent,
  Chip,
  Stack,
  Typography
} from '@mui/material';
import {
  Science as ScenarioIcon,
  Emergency as EmergencyIcon,
  CheckCircle as NormalIcon
} from '@mui/icons-material';
import DashboardHero from '../../components/common/DashboardHero';
import { EmptyState, ErrorState, LoadingState } from '../../components/common/StateFeedback';
import { adminService, AssessmentScenario } from '../../services/adminService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatPersianPlainNumber } from '../../utils/text';

export default function AdminScenariosPage() {
  const [scenarios, setScenarios] = useState<AssessmentScenario[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadScenarios = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await adminService.listAssessmentScenarios();
      setScenarios(Array.isArray(res) ? res : []);
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در بارگذاری سناریوهای ارزیابی.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadScenarios();
  }, [loadScenarios]);

  const emergencyCount = scenarios.filter((s) => s.expectedEmergency).length;

  return (
    <Stack spacing={3}>
      <DashboardHero
        title="سناریوهای ارزیابی علائم"
        subtitle="مجموعه آزمون ثابت برای سنجش دقت موتور ارزیابی علائم و تشخیص موارد اورژانسی"
        icon={<ScenarioIcon />}
        gradient="linear-gradient(135deg, #6D28D9 0%, #4F46E5 50%, #0F766E 100%)"
      >
        <Stack direction="row" spacing={1.5} sx={{ flexWrap: 'wrap' }}>
          <Chip
            label={`${formatPersianPlainNumber(scenarios.length)} سناریو`}
            sx={{ bgcolor: 'rgba(255,255,255,.18)', color: '#fff', fontWeight: 700 }}
          />
          <Chip
            label={`${formatPersianPlainNumber(emergencyCount)} مورد اورژانسی`}
            sx={{ bgcolor: 'rgba(255,255,255,.18)', color: '#fff', fontWeight: 700 }}
          />
        </Stack>
      </DashboardHero>

      {error && <ErrorState message={error} onRetry={loadScenarios} />}
      {loading ? (
        <LoadingState />
      ) : scenarios.length === 0 ? (
        <EmptyState title="سناریویی ثبت نشده است" />
      ) : (
        <Stack spacing={2}>
          {scenarios.map((scenario) => (
            <Card key={scenario.scenarioId}>
              <CardContent>
                <Stack spacing={1.5}>
                  <Stack
                    direction="row"
                    spacing={1}
                    sx={{ alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap' }}
                  >
                    <Typography variant="subtitle2" sx={{ fontWeight: 700 }} dir="ltr">
                      {scenario.scenarioId}
                    </Typography>
                    <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap' }}>
                      <Chip
                        size="small"
                        icon={scenario.expectedEmergency ? <EmergencyIcon /> : <NormalIcon />}
                        label={scenario.expectedEmergency ? 'اورژانسی' : 'غیر اورژانسی'}
                        color={scenario.expectedEmergency ? 'error' : 'success'}
                      />
                      <Chip
                        size="small"
                        variant="outlined"
                        label={`تخصص مورد انتظار: ${
                          scenario.expectedSpecialtyId
                            ? formatPersianPlainNumber(scenario.expectedSpecialtyId)
                            : 'ندارد'
                        }`}
                      />
                    </Stack>
                  </Stack>
                  <Box
                    sx={{
                      p: 1.5,
                      borderRadius: 2,
                      bgcolor: 'background.default',
                      border: '1px solid',
                      borderColor: 'divider'
                    }}
                  >
                    <Typography variant="body2">{scenario.inputText}</Typography>
                  </Box>
                </Stack>
              </CardContent>
            </Card>
          ))}
        </Stack>
      )}
    </Stack>
  );
}
