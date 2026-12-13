let openModalCount = 0;
let savedOverflow: { body: string; html: string } | null = null;

export function acquireModalBackdropLock(): () => void {
  if (typeof document === 'undefined') {
    return () => {};
  }
  if (openModalCount === 0) {
    savedOverflow = {
      body: document.body.style.overflow,
      html: document.documentElement.style.overflow,
    };
    document.body.style.overflow = 'hidden';
    document.documentElement.style.overflow = 'hidden';
    document.body.dataset.modalOpen = 'true';
  }
  openModalCount += 1;

  let released = false;
  return () => {
    if (released) return;
    released = true;
    openModalCount = Math.max(0, openModalCount - 1);
    if (openModalCount === 0) {
      if (savedOverflow) {
        document.body.style.overflow = savedOverflow.body;
        document.documentElement.style.overflow = savedOverflow.html;
        savedOverflow = null;
      }
      delete document.body.dataset.modalOpen;
    }
  };
}
