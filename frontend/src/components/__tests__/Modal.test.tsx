import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { __resetModalHistoryForTests } from '../../utils/modalHistory';
import { Modal } from '../ui/Modal';

describe('Modal', () => {
  beforeEach(() => {
    __resetModalHistoryForTests();
    window.history.replaceState(null, '', window.location.href);
  });
  it('exposes accessible dialog attributes and closes on Escape or backdrop click', () => {
    const onClose = vi.fn();
    render(
      <Modal titleId="test-modal-title" onClose={onClose}>
        <h2 id="test-modal-title">Test Dialog</h2>
        <button type="button">Inside Action</button>
      </Modal>,
    );

    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveAttribute('aria-modal', 'true');
    expect(dialog).toHaveAttribute('aria-labelledby', 'test-modal-title');

    fireEvent.mouseDown(screen.getByText('Test Dialog'));
    expect(onClose).not.toHaveBeenCalled();

    fireEvent.keyDown(document, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);

    fireEvent.mouseDown(dialog);
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('respects closeDisabled on Escape and backdrop click', () => {
    const onClose = vi.fn();
    render(
      <Modal titleId="locked-title" onClose={onClose} closeDisabled>
        <h2 id="locked-title">Locked Dialog</h2>
      </Modal>,
    );

    const dialog = screen.getByRole('dialog');
    fireEvent.keyDown(document, { key: 'Escape' });
    fireEvent.mouseDown(dialog);
    expect(onClose).not.toHaveBeenCalled();
  });

  it('ref-counts body scroll lock and data-modal-open across nested modals', () => {
    const { unmount: unmountOuter } = render(
      <Modal titleId="outer-title" onClose={vi.fn()}>
        <h2 id="outer-title">Outer</h2>
      </Modal>,
    );
    expect(document.body.style.overflow).toBe('hidden');
    expect(document.body.dataset.modalOpen).toBe('true');

    const { unmount: unmountInner } = render(
      <Modal titleId="inner-title" onClose={vi.fn()}>
        <h2 id="inner-title">Inner</h2>
      </Modal>,
    );
    unmountInner();
    expect(document.body.style.overflow).toBe('hidden');
    expect(document.body.dataset.modalOpen).toBe('true');

    unmountOuter();
    expect(document.body.style.overflow).toBe('');
    expect(document.body.dataset.modalOpen).toBeUndefined();
  });

  it('closes only the topmost modal on popstate and keeps floating neon framing classes', () => {
    const onCloseOuter = vi.fn();
    const onCloseInner = vi.fn();

    render(
      <Modal titleId="outer-history-title" onClose={onCloseOuter}>
        <h2 id="outer-history-title">Outer</h2>
      </Modal>,
    );
    const outerState = window.history.state;

    render(
      <Modal titleId="inner-history-title" onClose={onCloseInner}>
        <h2 id="inner-history-title">Inner</h2>
      </Modal>,
    );

    const dialogs = screen.getAllByRole('dialog');
    expect(dialogs[0]).toHaveClass('p-2.5', 'pt-3.5');
    const outerPanel = dialogs[0]?.querySelector('[tabindex="-1"]');
    expect(outerPanel).toHaveClass('neo-panel-purple', 'max-h-[92dvh]');

    window.dispatchEvent(new PopStateEvent('popstate', { state: outerState }));
    expect(onCloseInner).toHaveBeenCalledTimes(1);
    expect(onCloseOuter).not.toHaveBeenCalled();
  });

  it('does not immediately close a replacement modal mounted when a previous modal unmounts', async () => {
    const onCloseFirst = vi.fn();
    const onCloseSecond = vi.fn();

    const { rerender } = render(
      <Modal titleId="first-modal-title" onClose={onCloseFirst}>
        <h2 id="first-modal-title">First</h2>
      </Modal>,
    );

    const firstState = window.history.state;
    rerender(
      <Modal titleId="second-modal-title" onClose={onCloseSecond}>
        <h2 id="second-modal-title">Second</h2>
      </Modal>,
    );

    window.dispatchEvent(new PopStateEvent('popstate', { state: firstState }));
    expect(onCloseFirst).not.toHaveBeenCalled();
    expect(onCloseSecond).not.toHaveBeenCalled();

    window.dispatchEvent(new PopStateEvent('popstate', { state: null }));
    expect(onCloseSecond).toHaveBeenCalledTimes(1);
  });

  it('does not steal focus or drop backdrop lock when closeDisabled changes on parent modal', () => {
    const onCloseParent = vi.fn();
    const { rerender } = render(
      <>
        <Modal titleId="parent-title" onClose={onCloseParent} closeDisabled={false}>
          <h2 id="parent-title">Parent</h2>
          <button type="button">Parent Button</button>
        </Modal>
      </>,
    );

    rerender(
      <>
        <Modal titleId="parent-title" onClose={onCloseParent} closeDisabled={true}>
          <h2 id="parent-title">Parent</h2>
          <button type="button">Parent Button</button>
        </Modal>
        <Modal titleId="child-title" onClose={vi.fn()}>
          <h2 id="child-title">Child</h2>
          <button type="button">Child Button</button>
        </Modal>
      </>,
    );

    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Child Button' }));
    expect(document.body.dataset.modalOpen).toBe('true');

    fireEvent.keyDown(document, { key: 'Escape' });
    expect(onCloseParent).not.toHaveBeenCalled();
  });
});
