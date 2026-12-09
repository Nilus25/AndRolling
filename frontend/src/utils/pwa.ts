export interface BeforeInstallPromptEvent extends Event {
  readonly platforms: string[];
  readonly userChoice: Promise<{ outcome: 'accepted' | 'dismissed'; platform: string }>;
  prompt(): Promise<void>;
}

interface NavigatorWithStandalone extends Navigator {
  standalone?: boolean;
}

export function isRunningStandalone(win: Window | undefined = typeof window !== 'undefined' ? window : undefined): boolean {
  if (!win) return false;
  const mediaMatch =
    typeof win.matchMedia === 'function' && win.matchMedia('(display-mode: standalone)').matches;
  const nav = win.navigator as NavigatorWithStandalone | undefined;
  return Boolean(mediaMatch || nav?.standalone);
}

export function isIosSafariBrowser(win: Window | undefined = typeof window !== 'undefined' ? window : undefined): boolean {
  if (!win || isRunningStandalone(win)) return false;
  const ua = win.navigator?.userAgent ?? '';
  const maxTouchPoints = win.navigator?.maxTouchPoints ?? 0;
  const isIosDevice = /iPhone|iPad|iPod/i.test(ua) || (/Macintosh/i.test(ua) && maxTouchPoints > 1);
  if (!isIosDevice) return false;
  const isNonSafariIos = /CriOS|FxiOS|EdgiOS|OPiOS|DuckDuckGo/i.test(ua);
  return !isNonSafariIos && /Safari/i.test(ua);
}

export function registerServiceWorker(
  onUpdateReady?: (registration: ServiceWorkerRegistration) => void,
): () => void {
  if (typeof window === 'undefined' || !('serviceWorker' in window.navigator)) {
    return () => {};
  }

  let cancelled = false;
  let trackedRegistration: ServiceWorkerRegistration | null = null;
  let installingWorker: ServiceWorker | null = null;

  const notifyIfWaiting = (registration: ServiceWorkerRegistration) => {
    if (!cancelled && registration.waiting && window.navigator.serviceWorker.controller) {
      onUpdateReady?.(registration);
    }
  };

  const handleStateChange = () => {
    if (installingWorker?.state === 'installed' && trackedRegistration) {
      notifyIfWaiting(trackedRegistration);
    }
  };

  const handleUpdateFound = () => {
    if (!trackedRegistration) return;
    if (installingWorker) {
      installingWorker.removeEventListener('statechange', handleStateChange);
    }
    installingWorker = trackedRegistration.installing;
    if (installingWorker) {
      installingWorker.addEventListener('statechange', handleStateChange);
    }
  };

  void window.navigator.serviceWorker
    .register('/sw.js', { scope: '/' })
    .then((registration) => {
      if (cancelled) return;
      trackedRegistration = registration;
      notifyIfWaiting(registration);
      registration.addEventListener('updatefound', handleUpdateFound);
    })
    .catch(() => undefined);

  return () => {
    cancelled = true;
    trackedRegistration?.removeEventListener('updatefound', handleUpdateFound);
    installingWorker?.removeEventListener('statechange', handleStateChange);
  };
}

export function requestServiceWorkerUpdate(registration: ServiceWorkerRegistration | null): void {
  if (!registration?.waiting || typeof window === 'undefined' || !('serviceWorker' in window.navigator)) {
    return;
  }

  let reloaded = false;
  const handleControllerChange = () => {
    if (reloaded) return;
    reloaded = true;
    window.navigator.serviceWorker.removeEventListener('controllerchange', handleControllerChange);
    window.location.reload();
  };

  window.navigator.serviceWorker.addEventListener('controllerchange', handleControllerChange);
  registration.waiting.postMessage({ type: 'SKIP_WAITING' });
}
