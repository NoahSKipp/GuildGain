import React from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import { Home, LogOut, Moon, Plus, Sun, Trophy, User, Users } from 'lucide-react';

interface LayoutProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  onQuickLog: () => void;
  onSignOut: () => void;
}

const navItems = [
  { to: '/', label: 'Today', icon: Home, end: true },
  { to: '/competitions', label: 'Compete', icon: Trophy, end: false },
  { to: '/guilds', label: 'Guilds', icon: Users, end: false },
  { to: '/profile', label: 'You', icon: User, end: false },
];

export const GuildGainMark: React.FC<{ size?: number }> = ({ size = 20 }) => (
  <svg width={size} height={size} viewBox="0 0 108 108" fill="none" aria-hidden="true">
    <path fill="currentColor" d="M54 14 L84 28 L84 56 C84 76 70 90 54 96 C38 90 24 76 24 56 L24 28 Z" />
    <path fill="var(--surface-card)" d="M54 27 L73 36 L73 55 C73 68 64 78 54 83 C44 78 35 68 35 55 L35 36 Z" />
    <path fill="var(--amber)" d="M49 41 H59 V50 H68 V58 H59 V67 H49 V58 H40 V50 H49 Z" />
  </svg>
);

export const Layout: React.FC<LayoutProps> = ({
  theme,
  onToggleTheme,
  onQuickLog,
  onSignOut,
}) => {
  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark">
            <GuildGainMark size={20} />
          </div>
          <span>GuildGain</span>
        </div>

        <nav className="nav-links" aria-label="Primary navigation">
          {navItems.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
            >
              <Icon size={18} strokeWidth={2} />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-footer">
          <button className="btn btn-primary btn-full" style={{ padding: '11px 16px', fontSize: 14 }} onClick={onQuickLog}>
            <Plus size={16} strokeWidth={2.5} />
            Log workout
          </button>
          <div className="row" style={{ gap: 6 }}>
            <button className="btn btn-ghost btn-sm" style={{ flex: 1 }} onClick={onToggleTheme}>
              {theme === 'dark' ? <Sun size={14} /> : <Moon size={14} />}
              {theme === 'dark' ? 'Light' : 'Dark'}
            </button>
            <button className="btn btn-ghost btn-sm" onClick={onSignOut} title="Sign out" aria-label="Sign out">
              <LogOut size={14} />
            </button>
          </div>
        </div>
      </aside>

      <main className="main-content">
        <Outlet />
      </main>

      <nav className="bottom-nav" aria-label="Mobile navigation">
        {navItems.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) => (isActive ? 'active' : '')}
          >
            <span className="nav-icon-wrap">
              <Icon size={20} strokeWidth={2} />
            </span>
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>
    </div>
  );
};
