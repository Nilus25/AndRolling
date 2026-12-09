import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { __resetModalHistoryForTests, registerModalHistory } from '../modalHistory';

describe('modalHistory', () => {
  beforeEach(() => {
    __resetModalHistoryForTests();
    window.history.replaceState({ appMarker: 'root' }, '', window.location.href);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    __resetModalHistoryForTests();
  });

  it('pushes modal state while preserving existing history state keys and closes on popstate', () => {
    const pushSpy = vi.spyOn(window.history, 'pushState');
    const onClose = vi.fn();

    const unregister = registerModalHistory({
      onClose,
      isCloseDisabled: () => false,
    });

    expect(pushSpy).toHaveBeenCalledTimes(1);
    const pushedState = pushSpy.mock.calls[0]?.[0] as Record<string, unknown>;
    expect(pushedState.appMarker).toBe('root');
    expect(typeof pushedState.__andRollingModalId).toBe('number');
    expect(pushSpy.mock.calls[0]?.[2]).toBe(window.location.href);

    window.dispatchEvent(new PopStateEvent('popstate', { state: { appMarker: 'root' } }));
    expect(onClose).toHaveBeenCalledTimes(1);

    unregister();
  });

  it('closes nested modals in LIFO order on popstate', () => {
    const pushSpy = vi.spyOn(window.history, 'pushState');
    const closeA = vi.fn();
    const closeB = vi.fn();

    const unregisterA = registerModalHistory({ onClose: closeA, isCloseDisabled: () => false });
    const stateA = pushSpy.mock.calls[0]?.[0] as Record<string, unknown>;

    const unregisterB = registerModalHistory({ onClose: closeB, isCloseDisabled: () => false });

    window.dispatchEvent(new PopStateEvent('popstate', { state: stateA }));
    expect(closeB).toHaveBeenCalledTimes(1);
    expect(closeA).not.toHaveBeenCalled();

    window.dispatchEvent(new PopStateEvent('popstate', { state: { appMarker: 'root' } }));
    expect(closeA).toHaveBeenCalledTimes(1);

    unregisterB();
    unregisterA();
  });

  it('calls history.back() once on programmatic close and ignores matching popstate for underlying modal', () => {
    const pushSpy = vi.spyOn(window.history, 'pushState');
    const backSpy = vi.spyOn(window.history, 'back').mockImplementation(() => {
      window.dispatchEvent(new PopStateEvent('popstate', { state: pushSpy.mock.calls[0]?.[0] }));
    });
    const closeA = vi.fn();
    const closeB = vi.fn();

    const unregisterA = registerModalHistory({ onClose: closeA, isCloseDisabled: () => false });
    const unregisterB = registerModalHistory({ onClose: closeB, isCloseDisabled: () => false });

    unregisterB();
    expect(backSpy).toHaveBeenCalledTimes(1);
    expect(closeA).not.toHaveBeenCalled();
    expect(closeB).not.toHaveBeenCalled();

    unregisterA();
  });

  it('blocks popstate closing when isCloseDisabled returns true and re-pushes guard state', () => {
    const pushSpy = vi.spyOn(window.history, 'pushState');
    const onClose = vi.fn();

    const unregister = registerModalHistory({
      onClose,
      isCloseDisabled: () => true,
    });

    window.dispatchEvent(new PopStateEvent('popstate', { state: { appMarker: 'root' } }));
    expect(onClose).not.toHaveBeenCalled();
    expect(pushSpy).toHaveBeenCalledTimes(2);

    unregister();
  });

  it('survives StrictMode double-mount cleanup/remount without spurious close', () => {
    const backSpy = vi.spyOn(window.history, 'back').mockImplementation(() => {});
    const onClose = vi.fn();

    const firstCleanup = registerModalHistory({ onClose, isCloseDisabled: () => false });
    firstCleanup();
    expect(backSpy).toHaveBeenCalledTimes(1);

    const secondCleanup = registerModalHistory({ onClose, isCloseDisabled: () => false });
    expect(onClose).not.toHaveBeenCalled();

    secondCleanup();
  });
});
