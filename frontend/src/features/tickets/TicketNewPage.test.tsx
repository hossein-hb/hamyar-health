import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import TicketNewPage from './TicketNewPage';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const meta = {
  categories: [
    {
      category: 'WALLET_TRANSACTION',
      label: 'تراکنش کیف پول',
      issueTypes: [
        { issueType: 'FAILED_WITHDRAWAL', label: 'برداشت ناموفق' },
        { issueType: 'EARNINGS_NOT_CREDITED', label: 'واریز نشدن درآمد جلسه به کیف پول' }
      ]
    },
    {
      category: 'APPOINTMENT_SESSION',
      label: 'نوبت و جلسه',
      issueTypes: [{ issueType: 'DOCTOR_NO_SHOW', label: 'حضور نداشتن پزشک در جلسه' }]
    },
    {
      category: 'OTHER',
      label: 'سایر',
      issueTypes: [{ issueType: 'OTHER', label: 'سایر' }]
    }
  ]
};

const walletTransaction = {
  id: 41,
  type: 'DEBIT',
  amount: '50000.00',
  balanceAfter: '10000.00',
  referenceType: 'APPOINTMENT_PAYMENT',
  referenceId: 501,
  description: 'پرداخت نوبت',
  createdAt: '2026-12-14T10:00:00Z'
};

const ledgerEntry = {
  id: 61,
  transactionType: 'APPOINTMENT_EARNING',
  amount: '100000.00',
  balanceAfter: '100000.00',
  referenceType: 'PAYMENT',
  referenceId: 99,
  appointmentId: 501,
  paymentId: 77,
  createdAt: '2026-12-14T10:00:00Z',
  executionMode: 'SIMULATED'
};

const patientAppointment = {
  id: 501,
  doctorId: 12,
  doctor: { id: 12, name: 'دکتر سارا فرهادی' },
  startAt: '2026-12-20T09:00:00Z',
  endAt: '2026-12-20T09:30:00Z',
  sessionType: 'VIRTUAL',
  status: 'CONFIRMED'
};

const doctorAppointment = {
  id: 502,
  patientId: 21,
  patient: { id: 21, name: 'احمد رضایی' },
  startAt: '2026-12-21T10:00:00Z',
  endAt: '2026-12-21T10:30:00Z',
  sessionType: 'IN_PERSON',
  status: 'CONFIRMED'
};

const pageOf = (content: unknown[]) => ({
  content,
  page: 0,
  size: 100,
  totalElements: content.length,
  totalPages: 1
});

function mockBackend(options: { createResult?: unknown } = {}) {
  mockedApiRequest.mockImplementation(async (url: string) => {
    if (url === '/tickets/meta') return meta as never;
    if (url.startsWith('/wallet/transactions')) return pageOf([walletTransaction]) as never;
    if (url.startsWith('/financial/doctor/me/ledger')) return pageOf([ledgerEntry]) as never;
    if (url.startsWith('/doctors/me/appointments')) return pageOf([doctorAppointment]) as never;
    if (url.startsWith('/appointments?')) return pageOf([patientAppointment]) as never;
    if (url === '/tickets') {
      if (options.createResult instanceof Error) throw options.createResult;
      if (options.createResult && typeof options.createResult === 'object' && 'reject' in options.createResult) {
        throw (options.createResult as { reject: unknown }).reject;
      }
      return (options.createResult ?? {
        id: 900,
        category: 'OTHER',
        issueType: 'OTHER',
        subject: 'مشکل',
        description: 'توضیح کامل مشکل',
        status: 'OPEN',
        createdAt: '2026-12-15T09:00:00Z',
        updatedAt: '2026-12-15T09:00:00Z',
        messageCount: 0,
        messages: []
      }) as never;
    }
    return {} as never;
  });
}

async function chooseOption(comboboxName: string, optionName: string | RegExp) {
  const combobox = await screen.findByRole('combobox', { name: comboboxName });
  fireEvent.mouseDown(combobox);
  fireEvent.click(await screen.findByRole('option', { name: optionName }));
}

function textFields() {
  const fields = screen.getAllByRole('textbox') as Array<
    HTMLInputElement | HTMLTextAreaElement
  >;
  return { subject: fields[0], description: fields[1] };
}

async function fillText() {
  const { subject, description } = textFields();
  fireEvent.change(subject, { target: { value: 'مشکل پرداخت' } });
  fireEvent.change(description, {
    target: { value: 'مبلغ از حساب من کم شد ولی نوبت ثبت نشد.' }
  });
}

describe('TicketNewPage', () => {
  afterEach(cleanup);

  beforeEach(() => {
    mockedApiRequest.mockReset();
    window.history.replaceState({}, '', '/tickets/new');
  });

  it('lets a patient pick a wallet category and submit an optional wallet transaction', async () => {
    mockBackend();
    const onNavigate = vi.fn();
    render(<TicketNewPage role="PATIENT" onNavigate={onNavigate} />);

    expect(await screen.findByText('کیف پول و تراکنش‌ها')).toBeDefined();
    expect(screen.getByText('جلسه‌های پزشک و بیمار')).toBeDefined();
    expect(screen.getByText('سایر مشکلات')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'انتخاب دسته کیف پول و تراکنش‌ها' }));
    await chooseOption('نوع مشکل', 'برداشت ناموفق');

    expect(await screen.findByRole('combobox', { name: 'تراکنش کیف پول' })).toBeDefined();
    expect(screen.queryByRole('combobox', { name: 'تراکنش مالی پزشک' })).toBeNull();
    await screen.findByText('انتخاب تراکنش اختیاری است.');
    await chooseOption('تراکنش کیف پول', /تراکنش #۴۱/);

    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/tickets', {
        method: 'POST',
        body: {
          category: 'WALLET_TRANSACTION',
          issueType: 'FAILED_WITHDRAWAL',
          subject: 'مشکل پرداخت',
          description: 'مبلغ از حساب من کم شد ولی نوبت ثبت نشد.',
          walletTransactionId: 41
        }
      });
    });
    expect(onNavigate).toHaveBeenCalledWith(
      'ticket-detail',
      expect.objectContaining({ id: 900, successMessage: 'تیکت شما با موفقیت ثبت شد.' })
    );
  });

  it('lets a doctor use the doctor financial ledger instead of the patient wallet', async () => {
    mockBackend();
    render(<TicketNewPage role="DOCTOR" onNavigate={vi.fn()} />);

    fireEvent.click(
      await screen.findByRole('button', { name: 'انتخاب دسته کیف پول و تراکنش‌ها' })
    );
    await chooseOption('نوع مشکل', 'واریز نشدن درآمد جلسه به کیف پول');

    expect(await screen.findByRole('combobox', { name: 'تراکنش مالی پزشک' })).toBeDefined();
    expect(screen.queryByRole('combobox', { name: 'تراکنش کیف پول' })).toBeNull();
    await screen.findByText('انتخاب تراکنش اختیاری است.');
    await chooseOption('تراکنش مالی پزشک', /تراکنش مالی #۶۱/);

    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/tickets', {
        method: 'POST',
        body: {
          category: 'WALLET_TRANSACTION',
          issueType: 'EARNINGS_NOT_CREDITED',
          subject: 'مشکل پرداخت',
          description: 'مبلغ از حساب من کم شد ولی نوبت ثبت نشد.',
          doctorFinancialTransactionId: 61
        }
      });
    });
  });

  it('requires an appointment for the appointment category and shows the appointment details', async () => {
    mockBackend();
    render(<TicketNewPage role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(
      await screen.findByRole('button', { name: 'انتخاب دسته جلسه‌های پزشک و بیمار' })
    );
    await chooseOption('نوع مشکل', 'حضور نداشتن پزشک در جلسه');
    await fillText();

    await screen.findByText('انتخاب نوبت برای این دسته الزامی است.');
    const appointmentSelect = screen.getByRole('combobox', { name: 'نوبت مرتبط' });
    fireEvent.mouseDown(appointmentSelect);
    const option = await screen.findByRole('option', { name: /دکتر سارا فرهادی/ });
    expect(option.textContent).toContain('ویزیت مجازی');
    fireEvent.keyDown(screen.getByRole('listbox'), { key: 'Escape' });

    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));
    expect(await screen.findByText('نوبت مرتبط را انتخاب کنید.')).toBeDefined();
    expect(mockedApiRequest).not.toHaveBeenCalledWith('/tickets', expect.anything());
  });

  it('prefills category and appointment from query parameters and submits the appointment id', async () => {
    mockBackend();
    window.history.replaceState({}, '', '/tickets/new?category=APPOINTMENT_SESSION&appointmentId=501');
    const onNavigate = vi.fn();
    render(
      <TicketNewPage
        role="PATIENT"
        initialParams={{ category: 'APPOINTMENT_SESSION', appointmentId: '501' }}
        onNavigate={onNavigate}
      />
    );

    await chooseOption('نوع مشکل', 'حضور نداشتن پزشک در جلسه');
    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/tickets', {
        method: 'POST',
        body: {
          category: 'APPOINTMENT_SESSION',
          issueType: 'DOCTOR_NO_SHOW',
          subject: 'مشکل پرداخت',
          description: 'مبلغ از حساب من کم شد ولی نوبت ثبت نشد.',
          appointmentId: 501
        }
      });
    });
  });

  it('validates subject and description on the client before calling the API', async () => {
    mockBackend();
    render(<TicketNewPage role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(await screen.findByRole('button', { name: 'انتخاب دسته سایر مشکلات' }));
    await chooseOption('نوع مشکل', 'سایر');
    const { subject, description } = textFields();
    fireEvent.change(subject, { target: { value: '   ' } });
    fireEvent.change(description, { target: { value: 'کوتاه' } });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    expect(await screen.findByText('عنوان تیکت الزامی است.')).toBeDefined();
    expect(screen.getByText('شرح مشکل باید حداقل ۱۰ کاراکتر باشد.')).toBeDefined();
    expect(mockedApiRequest).not.toHaveBeenCalledWith('/tickets', expect.anything());
  });

  it('shows server field errors from a 422 response', async () => {
    mockBackend({
      createResult: {
        reject: {
          status: 422,
          code: 'VAL-010',
          message: 'اطلاعات ارسالی معتبر نیست',
          fieldErrors: [{ field: 'subject', message: 'عنوان تیکت از سمت سرور نامعتبر است.' }]
        }
      }
    });
    render(<TicketNewPage role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(await screen.findByRole('button', { name: 'انتخاب دسته سایر مشکلات' }));
    await chooseOption('نوع مشکل', 'سایر');
    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    expect(await screen.findByText('عنوان تیکت از سمت سرور نامعتبر است.')).toBeDefined();
    expect(screen.getByRole('alert').textContent).toContain('اطلاعات ارسالی معتبر نیست');
  });

  it('pages through wallet transactions and selects a record older than the first 100', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/tickets/meta') return meta as never;
      if (url.startsWith('/wallet/transactions')) {
        const params = new URL(url, 'http://localhost').searchParams;
        const page = Number(params.get('page') || '0');
        expect(params.get('size')).toBe('20');
        const id = page === 5 ? 141 : 41 + page;
        return {
          content: [{ ...walletTransaction, id, description: `تراکنش صفحه ${page}` }],
          page,
          size: 20,
          totalElements: 141,
          totalPages: 8
        } as never;
      }
      if (url === '/tickets') {
        return { id: 901, category: 'WALLET_TRANSACTION', issueType: 'FAILED_WITHDRAWAL' } as never;
      }
      return {} as never;
    });
    render(<TicketNewPage role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(
      await screen.findByRole('button', { name: 'انتخاب دسته کیف پول و تراکنش‌ها' })
    );
    await chooseOption('نوع مشکل', 'برداشت ناموفق');
    await screen.findByText('صفحه ۱ از ۸');

    for (let next = 2; next <= 6; next += 1) {
      const nextButton = screen.getByRole('button', { name: 'صفحه بعدی' });
      await waitFor(() => expect(nextButton.hasAttribute('disabled')).toBe(false));
      fireEvent.click(nextButton);
      await screen.findByText(`صفحه ${next.toLocaleString('fa-IR')} از ۸`);
    }

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/wallet/transactions?page=5&size=20');
    });
    await chooseOption('تراکنش کیف پول', /تراکنش #۱۴۱/);
    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/tickets', {
        method: 'POST',
        body: expect.objectContaining({ walletTransactionId: 141 })
      });
    });
  });

  it('pages through doctor ledger entries with the server page parameter', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/tickets/meta') return meta as never;
      if (url.startsWith('/financial/doctor/me/ledger')) {
        const params = new URL(url, 'http://localhost').searchParams;
        const page = Number(params.get('page') || '0');
        expect(params.get('size')).toBe('20');
        return {
          content: [{ ...ledgerEntry, id: page === 6 ? 141 : 61 + page }],
          page,
          size: 20,
          totalElements: 141,
          totalPages: 8
        } as never;
      }
      if (url === '/tickets') {
        return { id: 902, category: 'WALLET_TRANSACTION', issueType: 'EARNINGS_NOT_CREDITED' } as never;
      }
      return {} as never;
    });
    render(<TicketNewPage role="DOCTOR" onNavigate={vi.fn()} />);

    fireEvent.click(
      await screen.findByRole('button', { name: 'انتخاب دسته کیف پول و تراکنش‌ها' })
    );
    await chooseOption('نوع مشکل', 'واریز نشدن درآمد جلسه به کیف پول');
    await screen.findByText('صفحه ۱ از ۸');

    for (let next = 2; next <= 7; next += 1) {
      const nextButton = screen.getByRole('button', { name: 'صفحه بعدی' });
      await waitFor(() => expect(nextButton.hasAttribute('disabled')).toBe(false));
      fireEvent.click(nextButton);
      await screen.findByText(`صفحه ${next.toLocaleString('fa-IR')} از ۸`);
    }

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/financial/doctor/me/ledger?page=6&size=20');
    });
    await chooseOption('تراکنش مالی پزشک', /تراکنش مالی #۱۴۱/);
    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/tickets', {
        method: 'POST',
        body: expect.objectContaining({ doctorFinancialTransactionId: 141 })
      });
    });
  });

  it('pages through appointments and keeps a prefilled appointment that is not on the page', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/tickets/meta') return meta as never;
      if (url.startsWith('/appointments?')) {
        const params = new URL(url, 'http://localhost').searchParams;
        const page = Number(params.get('page') || '0');
        expect(params.get('size')).toBe('20');
        return {
          content: [{ ...patientAppointment, id: page === 1 ? 640 : 501 }],
          page,
          size: 20,
          totalElements: 40,
          totalPages: 2
        } as never;
      }
      if (url === '/tickets') {
        return { id: 903, category: 'APPOINTMENT_SESSION', issueType: 'DOCTOR_NO_SHOW' } as never;
      }
      return {} as never;
    });
    window.history.replaceState(
      {},
      '',
      '/tickets/new?category=APPOINTMENT_SESSION&appointmentId=999'
    );
    render(
      <TicketNewPage
        role="PATIENT"
        initialParams={{ category: 'APPOINTMENT_SESSION', appointmentId: '999' }}
        onNavigate={vi.fn()}
      />
    );

    await chooseOption('نوع مشکل', 'حضور نداشتن پزشک در جلسه');
    await screen.findByText('صفحه ۱ از ۲');
    expect(screen.getByText('نوبت انتخاب‌شده #۹۹۹')).toBeDefined();

    const nextButton = screen.getByRole('button', { name: 'صفحه بعدی' });
    await waitFor(() => expect(nextButton.hasAttribute('disabled')).toBe(false));
    fireEvent.click(nextButton);
    await screen.findByText('صفحه ۲ از ۲');
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith(
        expect.stringMatching(/^\/appointments\?.*page=1&size=20/)
      );
    });

    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/tickets', {
        method: 'POST',
        body: expect.objectContaining({ appointmentId: 999 })
      });
    });
  });

  it('shows a clear message for a 409 duplicate active ticket', async () => {
    mockBackend({
      createResult: {
        reject: {
          status: 409,
          code: 'BIZ-004',
          message: 'برای این نوبت یک تیکت باز دارید'
        }
      }
    });
    render(<TicketNewPage role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(await screen.findByRole('button', { name: 'انتخاب دسته سایر مشکلات' }));
    await chooseOption('نوع مشکل', 'سایر');
    await fillText();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت' }));

    await waitFor(() => {
      expect(screen.getByRole('alert').textContent).toContain('تیکت باز وجود دارد');
    });
  });
});
