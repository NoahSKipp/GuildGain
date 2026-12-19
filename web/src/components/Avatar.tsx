import React from 'react';
import { resolveAvatarUrl } from '../lib/format';

interface AvatarProps {
  name: string;
  avatarUrl?: string | null;
  size?: number;
}

export const Avatar: React.FC<AvatarProps> = ({ name, avatarUrl, size = 42 }) => {
  const resolved = resolveAvatarUrl(avatarUrl);
  if (resolved) {
    return (
      <img
        src={resolved}
        alt={name}
        className="avatar"
        style={{ width: size, height: size, background: 'var(--surface-elevated)' }}
      />
    );
  }
  const initials =
    name
      .trim()
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map((s) => s[0]!.toUpperCase())
      .join('') || 'G';

  return (
    <div
      className="avatar"
      style={{
        width: size,
        height: size,
        background: 'var(--primary-soft)',
        color: 'var(--primary)',
        fontSize: Math.max(12, Math.round(size * 0.36)),
      }}
    >
      {initials}
    </div>
  );
};
