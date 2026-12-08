export const PROJECTOR_STORAGE_KEY = 'androlling_projector_beam';
const PROJECTOR_PREFERENCE_EVENT = 'androlling:projector-preference';

export function readProjectorEnabled(): boolean {
  if (typeof window === 'undefined') {
    return false;
  }
  try {
    return window.localStorage.getItem(PROJECTOR_STORAGE_KEY) === '1';
  } catch {
    return false;
  }
}

export function writeProjectorEnabled(enabled: boolean): void {
  if (typeof window === 'undefined') {
    return;
  }
  try {
    window.localStorage.setItem(PROJECTOR_STORAGE_KEY, enabled ? '1' : '0');
  } catch {
    // ignore storage errors
  }
  window.dispatchEvent(new CustomEvent<boolean>(PROJECTOR_PREFERENCE_EVENT, { detail: enabled }));
}

export function subscribeProjectorEnabled(listener: (enabled: boolean) => void): () => void {
  if (typeof window === 'undefined') {
    return () => {};
  }
  const onCustom = (event: Event) => {
    const custom = event as CustomEvent<boolean>;
    if (typeof custom.detail === 'boolean') {
      listener(custom.detail);
    } else {
      listener(readProjectorEnabled());
    }
  };
  const onStorage = (event: StorageEvent) => {
    if (event.key === PROJECTOR_STORAGE_KEY) {
      listener(event.newValue === '1');
    }
  };
  window.addEventListener(PROJECTOR_PREFERENCE_EVENT, onCustom);
  window.addEventListener('storage', onStorage);
  return () => {
    window.removeEventListener(PROJECTOR_PREFERENCE_EVENT, onCustom);
    window.removeEventListener('storage', onStorage);
  };
}
