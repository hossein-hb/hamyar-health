export interface JitsiMeetingOptions {
  roomName: string;
  parentNode: HTMLElement;
  jwt: string;
  width?: string | number;
  height?: string | number;
  onload?: () => void;
}

export interface JitsiMeetExternalApiInstance {
  dispose(): void;
  addListener?(event: string, listener: (...args: unknown[]) => void): void;
  removeListener?(event: string, listener: (...args: unknown[]) => void): void;
}

export type JitsiMeetExternalApiConstructor = new (
  domain: string,
  options: JitsiMeetingOptions
) => JitsiMeetExternalApiInstance;

interface JitsiWindow extends Window {
  JitsiMeetExternalAPI?: JitsiMeetExternalApiConstructor;
}

const pendingScripts = new Map<string, Promise<JitsiMeetExternalApiConstructor>>();

/** Build the official JaaS IFrame API script URL from server-provided values. */
export function jitsiExternalApiScriptUrl(domain: string, appId: string): string {
  const host = domain.trim().replace(/^https?:\/\//i, '').replace(/\/+$/, '');
  const app = appId.trim();
  if (!host || !app) {
    throw new Error('Jitsi domain and App ID are required');
  }
  return `https://${host}/${encodeURIComponent(app)}/external_api.js`;
}

/**
 * Load the official Jitsi IFrame API once for the given JaaS tenant.
 *
 * The promise is shared across concurrent callers so two fast join attempts do not inject
 * duplicate scripts. A failed load removes the script and clears the cached promise for retry.
 */
export function loadJitsiExternalApi(
  domain: string,
  appId: string
): Promise<JitsiMeetExternalApiConstructor> {
  if (typeof window === 'undefined' || typeof document === 'undefined') {
    return Promise.reject(new Error('Jitsi IFrame API requires a browser environment'));
  }

  const existing = (window as JitsiWindow).JitsiMeetExternalAPI;
  if (typeof existing === 'function') {
    return Promise.resolve(existing);
  }

  const url = jitsiExternalApiScriptUrl(domain, appId);
  const cached = pendingScripts.get(url);
  if (cached) return cached;

  const promise = new Promise<JitsiMeetExternalApiConstructor>((resolve, reject) => {
    const script = document.createElement('script');
    script.src = url;
    script.async = true;
    script.dataset.hamyarJitsi = 'true';

    const clearHandlers = () => {
      script.onload = null;
      script.onerror = null;
    };

    script.onload = () => {
      clearHandlers();
      const api = (window as JitsiWindow).JitsiMeetExternalAPI;
      if (typeof api === 'function') {
        resolve(api);
      } else {
        script.remove();
        reject(new Error('Jitsi IFrame API did not become available'));
      }
    };

    script.onerror = () => {
      clearHandlers();
      script.remove();
      reject(new Error('Jitsi IFrame API failed to load'));
    };

    document.head.appendChild(script);
  }).catch((error: unknown) => {
    pendingScripts.delete(url);
    throw error;
  });

  pendingScripts.set(url, promise);
  return promise;
}
