import { useCallback, useEffect, useState } from 'react';
import {
  isIosSafariBrowser,
  isRunningStandalone,
  registerServiceWorker,
  requestServiceWorkerUpdate,
  type BeforeInstallPromptEvent,
} from '../utils/pwa';

export interface PwaState {
  canInstall: boolean;
  isStandalone: boolean;
  showIosInstallTip: boolean;
  updateReady: boolean;
  promptInstall: () => Promise<boolean>;
  applyUpdate: () => void;
  dismissUpdate: () => void;
}

export function usePwa(registerWorker = true): PwaState {
  const [deferredPrompt, setDeferredPrompt] = useState<BeforeInstallPromptEvent | null>(null);
  const [isStandalone, setIsStandalone] = useState<boolean>(() => isRunningStandalone());
  const [showIosInstallTip, setShowIosInstallTip] = useState<boolean>(() => isIosSafariBrowser());
  const [waitingRegistration, setWaitingRegistration] = useState<ServiceWorkerRegistration | null>(null);
  const [updateDismissed, setUpdateDismissed] = useState<boolean>(false);

  useEffect(() => {
    if (typeof window === 'undefined') return undefined;

    const handleBeforeInstallPrompt = (event: Event) => {
      event.preventDefault();
      setDeferredPrompt(event as BeforeInstallPromptEvent);
    };

    const handleAppInstalled = () => {
      setDeferredPrompt(null);
      setIsStandalone(true);
      setShowIosInstallTip(false);
    };

    const mediaQuery =
      typeof window.matchMedia === 'function' ? window.matchMedia('(display-mode: standalone)') : null;
    const handleDisplayModeChange = () => {
      const nextStandalone = isRunningStandalone();
      setIsStandalone(nextStandalone);
      if (nextStandalone) {
        setDeferredPrompt(null);
        setShowIosInstallTip(false);
      } else {
        setShowIosInstallTip(isIosSafariBrowser());
      }
    };

    window.addEventListener('beforeinstallprompt', handleBeforeInstallPrompt);
    window.addEventListener('appinstalled', handleAppInstalled);
    mediaQuery?.addEventListener?.('change', handleDisplayModeChange);

    return () => {
      window.removeEventListener('beforeinstallprompt', handleBeforeInstallPrompt);
      window.removeEventListener('appinstalled', handleAppInstalled);
      mediaQuery?.removeEventListener?.('change', handleDisplayModeChange);
    };
  }, []);

  useEffect(() => {
    if (!registerWorker) return undefined;
    return registerServiceWorker((registration) => {
      setWaitingRegistration(registration);
      setUpdateDismissed(false);
    });
  }, [registerWorker]);

  const promptInstall = useCallback(async (): Promise<boolean> => {
    if (!deferredPrompt) return false;
    try {
      await deferredPrompt.prompt();
      const choice = await deferredPrompt.userChoice;
      if (choice.outcome === 'accepted') {
        setDeferredPrompt(null);
        return true;
      }
      return false;
    } catch {
      return false;
    }
  }, [deferredPrompt]);

  const applyUpdate = useCallback(() => {
    requestServiceWorkerUpdate(waitingRegistration);
  }, [waitingRegistration]);

  const dismissUpdate = useCallback(() => {
    setUpdateDismissed(true);
  }, []);

  return {
    canInstall: !isStandalone && deferredPrompt !== null,
    isStandalone,
    showIosInstallTip: !isStandalone && showIosInstallTip,
    updateReady: waitingRegistration !== null && !updateDismissed,
    promptInstall,
    applyUpdate,
    dismissUpdate,
  };
}
