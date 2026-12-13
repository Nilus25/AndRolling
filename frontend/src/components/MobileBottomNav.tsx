import { Film, ListVideo, User } from 'lucide-react';
import type { MobileTab } from '../hooks/useAppRouter';

interface MobileBottomNavProps {
  mobileTab: MobileTab;
  isGuest: boolean;
  hasLastGeneratedPrompt: boolean;
  onSelectTab: (tab: MobileTab) => void;
}

export function MobileBottomNav({
  mobileTab,
  isGuest,
  hasLastGeneratedPrompt,
  onSelectTab,
}: MobileBottomNavProps) {
  const tabs = [
    {
      id: 'profile' as const,
      label: isGuest ? 'Guest' : 'Profile',
      icon: User,
      badge: isGuest ? false : hasLastGeneratedPrompt,
    },
    { id: 'roulette' as const, label: 'Roulette', icon: Film, badge: false },
    { id: 'watchlist' as const, label: 'Watchlist', icon: ListVideo, badge: false },
  ];

  return (
    <nav
      aria-label="Mobile navigation"
      className="fixed inset-x-0 bottom-0 z-40 grid grid-cols-3 border-t-2 border-[#B5179E]/75 bg-[#090118]/[0.97] pb-[env(safe-area-inset-bottom)] lg:hidden"
    >
      {tabs.map(({ id, label, icon: Icon, badge }) => {
        const active = mobileTab === id;
        return (
          <button
            key={id}
            type="button"
            onClick={() => onSelectTab(id)}
            aria-current={active ? 'page' : undefined}
            className={`relative flex flex-col items-center justify-center gap-1 py-2.5 text-[11px] font-bold transition ${
              active ? 'text-[#39FF14]' : 'text-purple-200/70 hover:text-white'
            }`}
          >
            {active && (
              <span className="absolute top-0 inset-x-4 h-0.5 rounded-full bg-[#39FF14] shadow-[0_0_10px_#39FF14]" />
            )}
            <span className="relative">
              <Icon className="h-5 w-5" aria-hidden="true" />
              {badge && (
                <span className="absolute -top-1 -right-1.5 h-2 w-2 rounded-full bg-[#FF1E8A] shadow-[0_0_8px_#FF1E8A]" />
              )}
            </span>
            <span>{label}</span>
          </button>
        );
      })}
    </nav>
  );
}
