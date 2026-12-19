import React from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import { Home, LogOut, Moon, Plus, Settings, Sun, Trophy, User, Users } from 'lucide-react';

interface LayoutProps {
  theme: 'dark' | 'light';
  isAdmin?: boolean;
  onToggleTheme: () => void;
  onQuickLog: () => void;
  onSignOut: () => void;
}

const baseNavItems = [
  { to: '/', label: 'Today', icon: Home, end: true },
  { to: '/competitions', label: 'Compete', icon: Trophy, end: false },
  { to: '/guilds', label: 'Guilds', icon: Users, end: false },
  { to: '/profile', label: 'Profile', icon: User, end: false },
];

export const GuildGainMark: React.FC<{ size?: number }> = ({ size = 20 }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" aria-hidden="true">
    <path
      d="M12 2.5L19.5 6V12.2C19.5 16.9 16.2 20.1 12 21.5C7.8 20.1 4.5 16.9 4.5 12.2V6L12 2.5Z"
      stroke="currentColor"
      strokeWidth="1.75"
      strokeLinejoin="round"
    />
    <path
      d="M8.75 12.25H15.25M12 9V15.5"
      stroke="var(--accent-teal)"
      strokeWidth="1.75"
      strokeLinecap="round"
    />
  </svg>
);

export const Layout: React.FC<LayoutProps> = ({
  theme,
  isAdmin = false,
  onToggleTheme,
  onQuickLog,
  onSignOut,
}) => {
  const navItems = isAdmin
    ? [...baseNavItems, { to: '/admin', label: 'Admin', icon: Settings, end: false }]
    : baseNavItems;

  return (
    <div className="min-h-screen flex bg-canvas text-ink">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:flex w-[224px] shrink-0 bg-surface border-r border-hairline flex-col px-3 py-5 sticky top-0 h-screen">
        <div className="flex items-center gap-2.5 px-2.5 pb-6">
          <div className="w-8 h-8 rounded-md bg-subtle border border-hairline flex items-center justify-center text-ink shrink-0">
            <GuildGainMark size={18} />
          </div>
          <span className="text-base font-semibold tracking-tight text-ink">GuildGain</span>
        </div>

        <nav className="flex-1 flex flex-col gap-1" aria-label="Primary navigation">
          {navItems.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                `flex items-center gap-3 px-3 py-2 rounded-md text-sm font-medium transition-colors duration-150 ease-out ${
                  isActive
                    ? 'bg-teal-soft text-teal'
                    : 'text-ink-secondary hover:bg-subtle hover:text-ink'
                }`
              }
            >
              <Icon size={17} strokeWidth={1.75} />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="pt-4 border-t border-hairline flex flex-col gap-2">
          <button type="button" className="gg-btn-primary w-full" onClick={onQuickLog}>
            <Plus size={15} strokeWidth={2} />
            <span>Log workout</span>
          </button>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              className="gg-btn-ghost gg-btn-sm flex-1 justify-start"
              onClick={onToggleTheme}
            >
              {theme === 'dark' ? <Sun size={14} /> : <Moon size={14} />}
              <span>{theme === 'dark' ? 'Light mode' : 'Dark mode'}</span>
            </button>
            <button
              type="button"
              className="gg-btn-ghost gg-btn-sm px-2"
              onClick={onSignOut}
              title="Sign out"
              aria-label="Sign out"
            >
              <LogOut size={14} />
            </button>
          </div>
        </div>
      </aside>

      {/* Main Content */}
      <main className="flex-1 min-w-0 w-full max-w-[1120px] mx-auto px-4 sm:px-8 py-6 lg:py-8 pb-24 lg:pb-12">
        <Outlet />
      </main>

      {/* Mobile Bottom Navigation */}
      <nav
        className={`lg:hidden fixed inset-x-0 bottom-0 z-40 bg-surface border-t border-hairline grid ${
          isAdmin ? 'grid-cols-5' : 'grid-cols-4'
        } px-2 py-1.5`}
        aria-label="Mobile navigation"
      >
        {navItems.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) =>
              `flex flex-col items-center justify-center gap-1 py-1.5 rounded-md text-xs font-medium transition-colors duration-150 ease-out ${
                isActive ? 'text-teal' : 'text-ink-secondary'
              }`
            }
          >
            <Icon size={18} strokeWidth={1.75} />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>
    </div>
  );
};
