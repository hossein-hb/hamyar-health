import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import JaasMeeting, { type JaasMeetingConfig } from './JaasMeeting';
import { loadJitsiExternalApi } from '../../services/jitsiExternalApi';

vi.mock('../../services/jitsiExternalApi', () => ({
  loadJitsiExternalApi: vi.fn()
}));

const mockedLoadJitsiExternalApi = vi.mocked(loadJitsiExternalApi);

type JitsiListener = (...args: unknown[]) => void;

interface FakeJitsiOptions {
  roomName: string;
  parentNode: HTMLElement;
  jwt: string;
  onload?: () => void;
}

class FakeJitsiMeetExternalAPI {
  static instances: FakeJitsiMeetExternalAPI[] = [];
  domain: string;
  options: FakeJitsiOptions;
  disposed = false;
  listeners = new Map<string, JitsiListener[]>();
  removedListeners: Array<{ event: string; listener: JitsiListener }> = [];

  constructor(domain: string, options: FakeJitsiOptions) {
    this.domain = domain;
    this.options = options;
    FakeJitsiMeetExternalAPI.instances.push(this);
    options.onload?.();
  }

  addListener(event: string, listener: JitsiListener) {
    const current = this.listeners.get(event) ?? [];
    current.push(listener);
    this.listeners.set(event, current);
  }

  removeListener(event: string, listener: JitsiListener) {
    this.removedListeners.push({ event, listener });
    const current = this.listeners.get(event) ?? [];
    this.listeners.set(event, current.filter((item) => item !== listener));
  }

  dispose() {
    this.disposed = true;
  }
}

const baseMeeting: JaasMeetingConfig = {
  domain: '8x8.vc',
  appId: 'vpaas-magic-cookie-test-app',
  roomName: 'hamyar-test-room',
  token: 'signed-jaas-token',
  expiresAt: new Date(Date.now() + 30 * 60 * 1000).toISOString()
};

describe('JaasMeeting', () => {
  beforeEach(() => {
    mockedLoadJitsiExternalApi.mockReset();
    mockedLoadJitsiExternalApi.mockResolvedValue(FakeJitsiMeetExternalAPI as never);
    FakeJitsiMeetExternalAPI.instances = [];
  });

  afterEach(() => {
    cleanup();
  });

  it('creates one IFrame instance and does not recreate it on rerender', async () => {
    const onClose = vi.fn();
    const view = render(<JaasMeeting meeting={baseMeeting} onClose={onClose} />);

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    const instance = FakeJitsiMeetExternalAPI.instances[0];
    expect(instance.domain).toBe('8x8.vc');
    expect(instance.options.roomName).toBe('vpaas-magic-cookie-test-app/hamyar-test-room');
    expect(instance.options.jwt).toBe('signed-jaas-token');
    expect(screen.queryByTestId('jaas-meeting-loading')).toBeNull();

    view.rerender(<JaasMeeting meeting={{ ...baseMeeting }} onClose={onClose} />);
    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(mockedLoadJitsiExternalApi).toHaveBeenCalledTimes(1);
    expect(mockedLoadJitsiExternalApi).toHaveBeenCalledWith(
      '8x8.vc',
      'vpaas-magic-cookie-test-app'
    );
  });

  it('removes its readyToClose listener and disposes the instance on unmount', async () => {
    const onClose = vi.fn();
    const view = render(<JaasMeeting meeting={baseMeeting} onClose={onClose} />);

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    const instance = FakeJitsiMeetExternalAPI.instances[0];
    expect(instance.listeners.get('readyToClose')).toHaveLength(1);

    view.unmount();

    expect(instance.disposed).toBe(true);
    expect(
      instance.removedListeners.some((entry) => entry.event === 'readyToClose')
    ).toBe(true);
  });

  it('calls onClose when Jitsi emits readyToClose', async () => {
    const onClose = vi.fn();
    render(<JaasMeeting meeting={baseMeeting} onClose={onClose} />);

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    const handler = FakeJitsiMeetExternalAPI.instances[0].listeners.get('readyToClose')?.[0];
    expect(handler).toBeDefined();
    handler?.();

    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('shows an error state when the IFrame API fails and supports retry', async () => {
    mockedLoadJitsiExternalApi
      .mockRejectedValueOnce(new Error('load failed'))
      .mockResolvedValueOnce(FakeJitsiMeetExternalAPI as never);

    render(<JaasMeeting meeting={baseMeeting} onClose={vi.fn()} />);

    expect((await screen.findByTestId('jaas-meeting-error')).textContent).toContain(
      'امکان برقراری جلسه ویدیویی وجود ندارد'
    );
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);

    fireEvent.click(screen.getByTestId('retry-meeting-button'));

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(screen.queryByTestId('jaas-meeting-error')).toBeNull();
  });
});
