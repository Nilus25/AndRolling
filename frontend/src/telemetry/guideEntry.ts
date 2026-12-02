import { telemetry } from './index';
import { initWebVitals } from './webVitals';

initWebVitals(telemetry);

const locale = window.location.pathname.startsWith('/ca/') ? 'ca' : 'en';

document.addEventListener('click', (event) => {
  const target = event.target;
  if (!(target instanceof Element)) {
    return;
  }
  const ctaEl = target.closest<HTMLElement>('[data-cta]');
  const cta = ctaEl?.dataset.cta;
  if (cta) {
    telemetry.trackEvent('guide_cta_click', { cta, locale });
  }
});
