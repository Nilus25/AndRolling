import { act, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { usePwa } from '../../hooks/usePwa';
import { InstallAppAction } from '../ui/InstallAppAction';
import { PwaUpdateToast } from '../ui/PwaUpdateToast';

describe('PWA install & update UI', () => {
  it('captures beforeinstallprompt and resolves installation in usePwa', async () => {
    const promptSpy = vi.fn().mockResolvedValue(undefined);
    const { result } = renderHook(() => usePwa(false));

    expect(result.current.canInstall).toBe(false);

    const promptEvent = new Event('beforeinstallprompt') as Event & {
      prompt: () => Promise<void>;
      userChoice: Promise<{ outcome: 'accepted' | 'dismissed'; platform: string }>;
    };
    promptEvent.prompt = promptSpy;
    promptEvent.userChoice = Promise.resolve({ outcome: 'accepted', platform: 'web' });

    act(() => {
      window.dispatchEvent(promptEvent);
    });

    expect(result.current.canInstall).toBe(true);

    let accepted = false;
    await act(async () => {
      accepted = await result.current.promptInstall();
    });

    expect(promptSpy).toHaveBeenCalledTimes(1);
    expect(accepted).toBe(true);
    expect(result.current.canInstall).toBe(false);
  });

  it('hides sidebar InstallAppAction when standalone and renders prompt/tip when applicable', () => {
    const promptInstall = vi.fn().mockResolvedValue(true);

    const { rerender } = render(
      <InstallAppAction
        pwa={{ canInstall: true, isStandalone: true, showIosInstallTip: false, promptInstall }}
        variant="sidebar"
      />,
    );
    expect(screen.queryByRole('button', { name: 'Install app' })).not.toBeInTheDocument();

    rerender(
      <InstallAppAction
        pwa={{ canInstall: true, isStandalone: false, showIosInstallTip: false, promptInstall }}
        variant="sidebar"
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Install app' }));
    expect(promptInstall).toHaveBeenCalledTimes(1);

    rerender(
      <InstallAppAction
        pwa={{ canInstall: false, isStandalone: false, showIosInstallTip: true, promptInstall }}
        variant="settings"
      />,
    );
    const iosButton = screen.getByRole('button', { name: 'Install app' });
    fireEvent.click(iosButton);
    expect(screen.getByText(/Tap Share/i)).toBeInTheDocument();
  });

  it('renders Installed status badge inside settings variant when running standalone', () => {
    render(
      <InstallAppAction
        pwa={{
          canInstall: false,
          isStandalone: true,
          showIosInstallTip: false,
          promptInstall: vi.fn(),
        }}
        variant="settings"
      />,
    );
    expect(screen.getByText('Installed (standalone)')).toBeInTheDocument();
  });

  it('renders PwaUpdateToast and handles Reload and Dismiss actions', () => {
    const onReload = vi.fn();
    const onDismiss = vi.fn();

    const { rerender } = render(
      <PwaUpdateToast visible={false} onReload={onReload} onDismiss={onDismiss} />,
    );
    expect(screen.queryByText('New version ready.')).not.toBeInTheDocument();

    rerender(<PwaUpdateToast visible onReload={onReload} onDismiss={onDismiss} />);
    fireEvent.click(screen.getByRole('button', { name: 'Reload' }));
    expect(onReload).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Dismiss update notice' }));
    expect(onDismiss).toHaveBeenCalledTimes(1);
  });
});
