import { apiUrl } from '../api/config';
import { telemetry } from './index';
import { initWebVitals } from './webVitals';

initWebVitals(telemetry);

const locale = window.location.pathname.startsWith('/ca/') ? 'ca' : 'en';

void fetch(apiUrl('/api/auth/me'), { credentials: 'include' })
  .then((res) => {
    if (!res.ok) {
      return;
    }
    document.querySelectorAll<HTMLElement>('[data-auth-cta="guest"], [data-auth-cta="auth"]').forEach((el) => {
      el.classList.add('hidden');
      el.classList.remove('inline-flex');
    });
    document.querySelectorAll<HTMLElement>('[data-auth-cta="signed-in"]').forEach((el) => {
      el.classList.remove('hidden');
      el.classList.add('inline-flex');
    });
  })
  .catch(() => {});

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

  document.querySelectorAll<HTMLDetailsElement>('details[data-locale-menu][open]').forEach((menu) => {
    if (!menu.contains(target)) {
      menu.open = false;
    }
  });
});

document.addEventListener('keydown', (event) => {
  if (event.key === 'Escape') {
    document.querySelectorAll<HTMLDetailsElement>('details[data-locale-menu][open]').forEach((menu) => {
      menu.open = false;
    });
  }
});
