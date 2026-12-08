import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { Modal } from '../ui/Modal';

describe('Modal', () => {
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
});
