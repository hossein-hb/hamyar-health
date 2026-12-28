import React, { useEffect, useMemo, useState } from 'react';
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  MenuItem,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import { ExpandMore as ExpandMoreIcon, PlayArrow as RunIcon } from '@mui/icons-material';
import { ApiError, API_BASE_URL, apiRequest } from '../../services/apiClient';
import { ErrorState } from '../../components/common/StateFeedback';
import JalaliDatePicker from '../../components/common/JalaliDatePicker';
import { formatPersianPlainNumber } from '../../utils/text';

type JsonSchema = {
  $ref?: string;
  type?: string;
  format?: string;
  description?: string;
  example?: unknown;
  enum?: unknown[];
  properties?: Record<string, JsonSchema>;
  required?: string[];
  items?: JsonSchema;
  default?: unknown;
};

type ApiParameter = { name: string; in: string; required?: boolean; description?: string; schema?: JsonSchema };
type ApiOperation = {
  operationId?: string;
  summary?: string;
  description?: string;
  tags?: string[];
  parameters?: ApiParameter[];
  requestBody?: { required?: boolean; content?: Record<string, { schema?: JsonSchema }> };
  security?: unknown[];
};
type ApiDocument = {
  paths?: Record<string, Record<string, ApiOperation>>;
  components?: { schemas?: Record<string, JsonSchema> };
};
type OperationRow = { path: string; method: string; operation: ApiOperation; key: string };

const HTTP_METHODS = ['get', 'post', 'put', 'patch', 'delete'];

function methodColor(method: string): 'success' | 'primary' | 'warning' | 'error' | 'default' {
  if (method === 'get') return 'success';
  if (method === 'post') return 'primary';
  if (method === 'put' || method === 'patch') return 'warning';
  if (method === 'delete') return 'error';
  return 'default';
}

function createExample(schema: JsonSchema | undefined, document: ApiDocument, depth = 0): unknown {
  if (!schema || depth > 5) return '';
  if (schema.$ref) {
    const name = schema.$ref.split('/').pop() || '';
    return createExample(document.components?.schemas?.[name], document, depth + 1);
  }
  if (schema.example !== undefined) return schema.example;
  if (schema.default !== undefined) return schema.default;
  if (schema.enum?.length) return schema.enum[0];
  if (schema.type === 'object' || schema.properties) {
    return Object.fromEntries(Object.entries(schema.properties || {}).map(([key, value]) => [key, createExample(value, document, depth + 1)]));
  }
  if (schema.type === 'array') return [createExample(schema.items, document, depth + 1)];
  if (schema.type === 'boolean') return false;
  if (schema.type === 'integer' || schema.type === 'number') return 0;
  return '';
}

function requestSchema(operation: ApiOperation, mediaType = 'application/json'): JsonSchema | undefined {
  const content = operation.requestBody?.content;
  return content?.[mediaType]?.schema || Object.values(content || {})[0]?.schema;
}

function expandedQueryParameters(operation: ApiOperation, document: ApiDocument): ApiParameter[] {
  return (operation.parameters || []).filter((parameter) => parameter.in === 'query').flatMap((parameter) => {
    let schema = parameter.schema;
    if (schema?.$ref) {
      const name = schema.$ref.split('/').pop() || '';
      schema = document.components?.schemas?.[name] || schema;
    }
    if (schema?.properties) {
      return Object.entries(schema.properties).map(([name, propertySchema]) => ({
        name,
        in: 'query',
        description: propertySchema.description,
        required: schema?.required?.includes(name),
        schema: propertySchema
      }));
    }
    return [{ ...parameter, schema }];
  });
}

function isReminderCreation(path: string, method: string): boolean {
  return (path === '/reminders' && method === 'post') ||
    (path === '/requests/text' && method === 'post') ||
    (path === '/requests/voice' && method === 'post') ||
    (/^\/drafts\/\{[^}]+\}\/confirm$/.test(path) && method === 'post');
}

export default function ApiExplorerPage() {
  const [document, setDocument] = useState<ApiDocument | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [search, setSearch] = useState('');
  const [parameters, setParameters] = useState<Record<string, Record<string, string>>>({});
  const [bodies, setBodies] = useState<Record<string, string>>({});
  const [bodyModes, setBodyModes] = useState<Record<string, string>>({});
  const [files, setFiles] = useState<Record<string, File>>({});
  const [responses, setResponses] = useState<Record<string, { status?: number; text: string; error?: boolean }>>({});
  const [running, setRunning] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    fetch(`${API_BASE_URL}/v3/api-docs`, { credentials: 'include' })
      .then(async (response) => {
        if (!response.ok) throw new Error(`Swagger returned HTTP ${response.status}`);
        return response.json() as Promise<ApiDocument>;
      })
      .then((spec) => { if (active) setDocument(spec); })
      .catch(() => { if (active) setLoadError('دریافت فهرست Swagger ناموفق بود. وضعیت سرور را بررسی کنید.'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  const operations = useMemo<OperationRow[]>(() => {
    if (!document?.paths) return [];
    return Object.entries(document.paths).flatMap(([path, pathItem]) =>
      HTTP_METHODS.flatMap((method) => {
        const operation = pathItem[method];
        return operation ? [{ path, method, operation, key: `${method.toUpperCase()} ${path}` }] : [];
      })
    );
  }, [document]);

  const visibleOperations = useMemo(() => {
    const term = search.trim().toLocaleLowerCase();
    if (!term) return operations;
    return operations.filter(({ path, method, operation }) =>
      `${path} ${method} ${operation.summary || ''} ${(operation.tags || []).join(' ')}`.toLocaleLowerCase().includes(term)
    );
  }, [operations, search]);

  const groupedOperations = useMemo(() => {
    const groups = new Map<string, OperationRow[]>();
    visibleOperations.forEach((row) => {
      const tag = row.operation.tags?.[0] || 'سایر';
      groups.set(tag, [...(groups.get(tag) || []), row]);
    });
    return [...groups.entries()];
  }, [visibleOperations]);

  const contentTypes = (row: OperationRow) => Object.keys(row.operation.requestBody?.content || {});

  const bodyModeFor = (row: OperationRow) => bodyModes[row.key] || (contentTypes(row).includes('application/json') ? 'application/json' : contentTypes(row)[0] || 'application/json');

  const bodyFor = (row: OperationRow) => {
    if (bodies[row.key] !== undefined) return bodies[row.key];
    const schema = requestSchema(row.operation, bodyModeFor(row));
    return schema ? JSON.stringify(createExample(schema, document || {}), null, 2) : '';
  };

  const runOperation = async (row: OperationRow) => {
    const values = parameters[row.key] || {};
    const missingPathParam = [...row.path.matchAll(/\{([^}]+)\}/g)].find((match) => !values[match[1]]?.trim());
    if (missingPathParam) {
      setResponses((current) => ({ ...current, [row.key]: { text: `مقدار پارامتر ${missingPathParam[1]} را وارد کنید.`, error: true } }));
      return;
    }
    if (row.method === 'delete' && !window.confirm(`درخواست ${row.key} ممکن است داده‌ای را حذف کند. ادامه می‌دهید؟`)) return;

    let url = row.path.replace(/\{([^}]+)\}/g, (_, name: string) => encodeURIComponent(values[name] || ''));
    const query = new URLSearchParams();
    expandedQueryParameters(row.operation, document || {}).forEach((item) => {
      const value = values[`query:${item.name}`];
      if (value !== undefined && value.trim()) {
        if (item.schema?.type === 'array') value.split(',').map((part) => part.trim()).filter(Boolean).forEach((part) => query.append(item.name, part));
        else query.set(item.name, value.trim());
      }
    });
    const queryString = query.toString();
    if (queryString) url += `?${queryString}`;

    let body: unknown;
    if (row.operation.requestBody) {
      if (bodyModeFor(row) === 'multipart/form-data') {
        const schema = requestSchema(row.operation, 'multipart/form-data');
        const formData = new FormData();
        for (const [name, property] of Object.entries(schema?.properties || {})) {
          const file = files[`${row.key}:${name}`];
          if (property.format === 'binary') {
            if (file) formData.append(name, file);
          } else if (file) formData.append(name, file);
        }
        body = formData;
      } else {
        try { body = JSON.parse(bodyFor(row)); }
        catch { setResponses((current) => ({ ...current, [row.key]: { text: 'بدنه درخواست JSON معتبر نیست.', error: true } })); return; }
      }
    }

    setRunning(row.key);
    try {
      const result = await apiRequest<unknown>(url, { method: row.method.toUpperCase(), body });
      setResponses((current) => ({ ...current, [row.key]: { text: JSON.stringify(result ?? 'درخواست با موفقیت انجام شد.', null, 2) } }));
    } catch (error) {
      const status = error instanceof ApiError ? error.status : undefined;
      setResponses((current) => ({ ...current, [row.key]: { status, text: error instanceof Error ? error.message : String(error), error: true } }));
    } finally { setRunning(null); }
  };

  if (loading) return <Box sx={{ minHeight: 300, display: 'grid', placeItems: 'center' }}><CircularProgress aria-label="در حال دریافت فهرست API" /></Box>;
  if (loadError) return <ErrorState message={loadError} />;

  return (
    <Stack spacing={2.5}>
      <Box>
        <Typography variant="h4" gutterBottom sx={{ fontWeight: 800 }}>فهرست و اجرای APIها</Typography>
        <Typography variant="body2" color="text.secondary">
          عملیات این صفحه از Swagger زنده خوانده می‌شوند. دسترسی هر درخواست را سرور بر اساس نقش حساب بررسی می‌کند.
        </Typography>
      </Box>
      <TextField label="جستجو در عملیات" value={search} onChange={(event) => setSearch(event.target.value)} fullWidth />
      <Typography variant="caption" color="text.secondary">{formatPersianPlainNumber(visibleOperations.length)} عملیات در Swagger</Typography>

      {groupedOperations.map(([tag, rows]) => (
        <Box key={tag}>
          <Typography variant="h6" sx={{ mb: 1, fontWeight: 700 }}>{tag}</Typography>
          <Stack spacing={1}>
            {rows.map((row) => {
              const queryParams = expandedQueryParameters(row.operation, document || {});
              const pathParams = [...row.path.matchAll(/\{([^}]+)\}/g)].map((match) => match[1]);
              const response = responses[row.key];
              const blockedCreate = isReminderCreation(row.path, row.method);
              return (
                <Accordion key={row.key}>
                  <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                    <Stack direction="row" spacing={1} sx={{ minWidth: 0, alignItems: 'center' }}>
                      <Chip size="small" color={methodColor(row.method)} label={row.method.toUpperCase()} />
                      <Typography variant="body2" sx={{ overflowWrap: 'anywhere', fontFamily: 'monospace' }}>{row.path}</Typography>
                      <Typography variant="caption" color="text.secondary" sx={{ display: { xs: 'none', md: 'block' } }}>{row.operation.summary}</Typography>
                    </Stack>
                  </AccordionSummary>
                  <AccordionDetails>
                    <Stack spacing={2}>
                      {row.operation.description && <Typography variant="body2" color="text.secondary">{row.operation.description}</Typography>}
                      {!!pathParams.length && <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>{pathParams.map((name) => (
                        <TextField key={name} required label={`پارامتر مسیر: ${name}`} value={parameters[row.key]?.[name] || ''}
                          onChange={(event) => setParameters((current) => ({ ...current, [row.key]: { ...current[row.key], [name]: event.target.value } }))} />
                      ))}</Stack>}
                      {!!queryParams.length && <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ flexWrap: 'wrap' }}>{queryParams.map((param) => {
                        const options = param.schema?.enum || param.schema?.items?.enum || (param.schema?.type === 'boolean' ? [true, false] : []);
                        const queryKey = `${row.key}:${param.name}`;
                        const currentValue = parameters[row.key]?.[`query:${param.name}`] || '';
                        const setValue = (value: string) =>
                          setParameters((current) => ({ ...current, [row.key]: { ...current[row.key], [`query:${param.name}`]: value } }));
                        if (param.schema?.format === 'date' && !options.length) {
                          // The picker selects a Jalali day and emits the Gregorian YYYY-MM-DD expected by the API.
                          return (
                            <JalaliDatePicker
                              key={queryKey}
                              label={`پارامتر: ${param.name}`}
                              helperText={param.description || 'تاریخ را از تقویم شمسی انتخاب کنید.'}
                              value={currentValue}
                              onChange={setValue}
                            />
                          );
                        }
                        const inputType = param.schema?.type === 'integer' || param.schema?.type === 'number' ? 'number' : 'text';
                        return (
                          <TextField key={param.name} label={`پارامتر: ${param.name}`} helperText={param.description} value={currentValue}
                            type={inputType} select={Boolean(options.length)}
                            onChange={(event) => setValue(event.target.value)}>
                            {options.map((value) => <MenuItem key={String(value)} value={String(value)}><span dir="ltr">{String(value)}</span></MenuItem>)}
                          </TextField>
                        );
                      })}</Stack>}
                      {row.operation.requestBody && contentTypes(row).length > 1 && <TextField select label="قالب بدنه" value={bodyModeFor(row)}
                        onChange={(event) => setBodyModes((current) => ({ ...current, [row.key]: event.target.value }))}>
                        {contentTypes(row).map((type) => <MenuItem key={type} value={type}><span dir="ltr">{type}</span></MenuItem>)}
                      </TextField>}
                      {row.operation.requestBody && bodyModeFor(row) === 'multipart/form-data' && Object.entries(requestSchema(row.operation, 'multipart/form-data')?.properties || {}).map(([name, schema]) => (
                        <TextField key={name} type="file" label={name} required={requestSchema(row.operation, 'multipart/form-data')?.required?.includes(name)} helperText={schema.description || 'انتخاب فایل'}
                          slotProps={{ inputLabel: { shrink: true }, htmlInput: { accept: schema.format === 'binary' ? 'audio/*' : undefined } }}
                          onChange={(event) => { const file = (event.target as HTMLInputElement).files?.[0]; if (file) setFiles((current) => ({ ...current, [`${row.key}:${name}`]: file })); }} />
                      ))}
                      {row.operation.requestBody && bodyModeFor(row) !== 'multipart/form-data' && <TextField label="بدنه درخواست (JSON)" multiline minRows={5} value={bodyFor(row)}
                        onChange={(event) => setBodies((current) => ({ ...current, [row.key]: event.target.value }))} fullWidth slotProps={{ htmlInput: { dir: 'ltr', spellCheck: false } }} />}
                      {blockedCreate && <Alert severity="info">برای این endpoint در رابط کاربری مشتری امکان ساخت یادآور یا تأیید پیش‌نویس یادآور فعال نیست.</Alert>}
                      <Box>
                        <Button variant="contained" startIcon={<RunIcon />} disabled={running === row.key || blockedCreate} onClick={() => runOperation(row)}>
                          {running === row.key ? 'در حال اجرا...' : 'اجرای درخواست'}
                        </Button>
                      </Box>
                      {response && <Alert severity={response.error ? 'error' : 'success'}>
                        {response.status && <Typography variant="caption">HTTP {response.status}</Typography>}
                        <Box component="pre" sx={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', direction: 'ltr', textAlign: 'left', maxHeight: 320, overflow: 'auto', mb: 0 }}>{response.text}</Box>
                      </Alert>}
                    </Stack>
                  </AccordionDetails>
                </Accordion>
              );
            })}
          </Stack>
        </Box>
      ))}
      {!visibleOperations.length && <Alert severity="info">عملیاتی با این جستجو پیدا نشد.</Alert>}
    </Stack>
  );
}
