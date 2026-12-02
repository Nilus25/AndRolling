import { useState, type FormEvent } from 'react';
import { Lock, LogIn, Ticket, UserPlus } from 'lucide-react';
import { useI18n, withLangParam } from '../i18n';
import { MIN_PASSWORD_LENGTH } from '../utils/constants';
import { BrandHeader } from './ui/BrandHeader';
import { ErrorBanner } from './ui/ErrorBanner';
import { LocaleSwitcher } from './ui/LocaleSwitcher';

interface AuthPanelProps {
  onLogin: (username: string, password: string) => Promise<void>;
  onRegister: (username: string, password: string) => Promise<void>;
  onClearError?: () => void;
  onEnterAsGuest?: () => void;
  initialMode?: 'login' | 'register';
  error: string | null;
}

export function AuthPanel({
  onLogin,
  onRegister,
  onClearError,
  onEnterAsGuest,
  initialMode,
  error,
}: AuthPanelProps) {
  const { locale, t } = useI18n();
  const [mode, setMode] = useState<'login' | 'register'>(initialMode ?? 'login');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const switchMode = (nextMode: 'login' | 'register') => {
    setMode(nextMode);
    onClearError?.();
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!username.trim() || !password) return;
    setSubmitting(true);
    try {
      if (mode === 'login') {
        await onLogin(username.trim(), password);
      } else {
        await onRegister(username.trim(), password);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="neon-curtains min-h-screen flex flex-col items-center justify-center px-4 py-10">
      <div aria-hidden="true" className="neon-spotlight-left hidden sm:block" />
      <div aria-hidden="true" className="neon-spotlight-right hidden sm:block" />
      <div aria-hidden="true" className="neon-carpet-stage">
        <div className="neon-carpet" />
        <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>
      <div className="relative z-10 mb-3 rounded border border-[#FF1E56]/80 bg-[#1F0622]/90 px-3 py-1 font-mono text-[10px] font-black uppercase tracking-[0.25em] text-[#FF7A91] shadow-[0_0_18px_rgba(255,0,60,0.55)]">
        NEON LOBBY &middot; ADMIT ONE
        <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>
      <div className="neo-panel-purple relative z-10 w-full max-w-md overflow-hidden">
        <BrandHeader />

        <div className="p-6 space-y-5">
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              aria-pressed={mode === 'login'}
              onClick={() => switchMode('login')}
              className={`inline-flex items-center justify-center gap-2 rounded border-2 py-2 text-xs font-extrabold transition ${
                mode === 'login'
                  ? 'border-[#39FF14] bg-[#39FF14] text-[#090118]'
                  : 'border-purple-500/50 bg-[#090118] text-purple-200'
              }`}
            >
              <LogIn className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('auth.loginTab')}</span>
            </button>
            <button
              type="button"
              aria-pressed={mode === 'register'}
              onClick={() => switchMode('register')}
              className={`inline-flex items-center justify-center gap-2 rounded border-2 py-2 text-xs font-extrabold transition ${
                mode === 'register'
                  ? 'border-[#FF2A85] bg-[#FF2A85] text-white'
                  : 'border-purple-500/50 bg-[#090118] text-purple-200'
              }`}
            >
              <UserPlus className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('auth.registerTab')}</span>
            </button>
            <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>

          {error && <ErrorBanner message={error} onDismiss={onClearError} compact />}

          <form onSubmit={handleSubmit} className="space-y-3.5">
            <div className="space-y-1">
              <label htmlFor="auth-username" className="block text-xs font-bold text-purple-200">
                {t('auth.usernameLabel')}
              </label>
              <input
                id="auth-username"
                type="text"
                required
                autoComplete="username"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                className="w-full rounded border-2 border-purple-500/70 bg-[#090118] px-3.5 py-2.5 text-sm text-white placeholder-purple-300/40 focus:border-[#39FF14] focus:outline-none"
              />
              <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>

            <div className="space-y-1">
              <label htmlFor="auth-password" className="block text-xs font-bold text-purple-200">
                {t('auth.passwordLabel')}
              </label>
              <div className="relative">
                <Lock className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-purple-400" aria-hidden="true" />
                <input
                  id="auth-password"
                  type="password"
                  required
                  minLength={mode === 'register' ? MIN_PASSWORD_LENGTH : undefined}
                  autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder={mode === 'register' ? t('auth.passwordHint', { min: MIN_PASSWORD_LENGTH }) : t('auth.passwordPlaceholder')}
                  className="w-full rounded border-2 border-purple-500/70 bg-[#090118] pl-9 pr-3.5 py-2.5 text-sm text-white placeholder-purple-300/40 focus:border-[#39FF14] focus:outline-none"
                />
                <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>
              <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>

            <button
              type="submit"
              disabled={submitting || !username.trim() || !password}
              className="neo-btn-primary w-full py-3 font-neon text-base tracking-wider uppercase disabled:cursor-not-allowed"
            >
              {mode === 'login' ? t('auth.enterCinema') : t('auth.createAccount')}
            </button>
          </form>

          {onEnterAsGuest && (
            <div className="space-y-2.5 pt-1">
              <div className="flex items-center gap-3 text-[11px] font-bold uppercase tracking-widest text-purple-300/60">
                <span className="h-px flex-1 bg-purple-500/35" />
                <span>{t('auth.orDivider')}</span>
                <span className="h-px flex-1 bg-purple-500/35" />
                <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>
              <button
                type="button"
                onClick={onEnterAsGuest}
                className="inline-flex w-full items-center justify-center gap-2 rounded border-2 border-purple-500/60 bg-[#090118] px-4 py-2.5 text-xs font-extrabold text-purple-200 transition hover:border-[#39FF14] hover:text-[#39FF14]"
              >
                <Ticket className="h-4 w-4" aria-hidden="true" />
                <span>{t('auth.tryGuestMode')}</span>
              </button>
              <p className="text-center text-[11px] text-purple-200/70">
                {t('auth.guestModeHint')}
              </p>
              <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>
          )}
          <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>
        <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>

      <p className="relative z-10 mt-4 max-w-md text-center text-xs leading-relaxed text-purple-200/75">
        Spin our official watchlists and public lists from other users in Guest Mode or{' '}
        <a
          href={withLangParam('/how-to-export-imdb-watchlist', locale)}
          className="font-semibold text-[#00E5FF] underline decoration-[#00E5FF]/50 underline-offset-2 transition hover:text-[#FFE600] hover:decoration-[#FFE600]"
        >
          {t('app.footer.guideLink')} &rarr;
        </a>
      </p>
      <div className="relative z-10 mt-4">
        <LocaleSwitcher />
      </div>
    </div>
  );
}
