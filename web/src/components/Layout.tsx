import React from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import {
  Dumbbell,
  Home,
  LogOut,
  Moon,
  PlusCircle,
  Sun,
  Trophy,
  User,
  Users,
} from 'lucide-react';

interface LayoutProps {
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
  onQuickLog: () => void;
  onSignOut: () => void;
}

const navItems = [
  { to: '/', label: 'Home', icon: Home, end: true },
  { to: '/competitions', label: 'Compete', icon: Trophy, end: false },
  { to: '/guilds', label: 'Guilds', icon: Users, end: false },
  { to: '/profile', label: 'Profile', icon: User, end: false },
];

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
            <Dumbbell size={20} />
          </div>
          <span>GuildGain</span>
        </div>

        <nav className="nav-links">
          {navItems.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
            >
              <Icon size={18} />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-footer">
          <button className="btn btn-primary btn-full" onClick={onQuickLog}>
            <PlusCircle size={16} />
            Log Activity
          </button>
          <div className="row" style={{ justifyContent: 'space-between' }}>
            <button className="btn btn-ghost btn-sm" style={{ flex: 1 }} onClick={onToggleTheme}>
              {theme === 'dark' ? <Sun size={14} /> : <Moon size={14} />}
              {theme === 'dark' ? 'Light' : 'Dark'}
            </button>
            <button className="btn btn-ghost btn-sm" onClick={onSignOut} title="Sign Out">
              <LogOut size={14} />
            </button>
          </div>
        </div>
      </aside>

      <main className="main-content">
        <Outlet />
      </main>

      <nav className="bottom-nav">
        {navItems.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) => (isActive ? 'active' : '')}
          >
            <Icon size={20} />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>
    </div>
  );
};
