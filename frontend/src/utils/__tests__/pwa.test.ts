import { describe, expect, it, vi } from 'vitest';
import {
  isIosSafariBrowser,
  isRunningStandalone,
  registerServiceWorker,
  requestServiceWorkerUpdate,
} from '../pwa';

function createFakeWindow(options: {
  standaloneMedia?: boolean;
  navigatorStandalone?: boolean;
  userAgent?: string;
  maxTouchPoints?: number;
}) {
  return {
    matchMedia: (query: string) => ({
      matches: query === '(display-mode: standalone)' && Boolean(options.standaloneMedia),
    }),
    navigator: {
      standalone: options.navigatorStandalone,
      userAgent: options.userAgent ?? 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)',
      maxTouchPoints: options.maxTouchPoints ?? 0,
    },
  } as unknown as Window;
}

describe('pwa utilities', () => {
  it('detects standalone mode from matchMedia or iOS navigator.standalone', () => {
    expect(isRunningStandalone(createFakeWindow({}))).toBe(false);
    expect(isRunningStandalone(createFakeWindow({ standaloneMedia: true }))).toBe(true);
    expect(isRunningStandalone(createFakeWindow({ navigatorStandalone: true }))).toBe(true);
  });

  it('detects iOS Safari only when not already running standalone', () => {
    const iphoneSafari =
      'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1';
    const iphoneChrome =
      'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/130.0.0.0 Mobile/15E148 Safari/604.1';

    expect(isIosSafariBrowser(createFakeWindow({ userAgent: iphoneSafari }))).toBe(true);
    expect(isIosSafariBrowser(createFakeWindow({ userAgent: iphoneSafari, navigatorStandalone: true }))).toBe(false);
    expect(isIosSafariBrowser(createFakeWindow({ userAgent: iphoneChrome }))).toBe(false);
    expect(isIosSafariBrowser(createFakeWindow({ userAgent: 'Mozilla/5.0 (Linux; Android 14)' }))).toBe(false);
  });

  it('registers /sw.js and triggers update callback only when an active controller exists', async () => {
    const registerMock = vi.fn().mockResolvedValue({
      waiting: { state: 'installed' },
      installing: null,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    });

    vi.stubGlobal('navigator', {
      ...window.navigator,
      serviceWorker: {
        register: registerMock,
        controller: { state: 'activated' },
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
      },
    });

    const onUpdateReady = vi.fn();
    const cleanup = registerServiceWorker(onUpdateReady);

    await vi.waitFor(() => {
      expect(registerMock).toHaveBeenCalledWith('/sw.js', { scope: '/' });
      expect(onUpdateReady).toHaveBeenCalledTimes(1);
    });
    cleanup();
    vi.unstubAllGlobals();
  });

  it('posts SKIP_WAITING cleanly via requestServiceWorkerUpdate', () => {
    const postMessage = vi.fn();
    const addEventListener = vi.fn();
    const registration = {
      waiting: { postMessage },
    } as unknown as ServiceWorkerRegistration;

    vi.stubGlobal('navigator', {
      ...window.navigator,
      serviceWorker: {
        addEventListener,
        removeEventListener: vi.fn(),
      },
    });

    requestServiceWorkerUpdate(registration);
    expect(addEventListener).toHaveBeenCalledWith('controllerchange', expect.any(Function));
    expect(postMessage).toHaveBeenCalledWith({ type: 'SKIP_WAITING' });
    vi.unstubAllGlobals();
  });
});
