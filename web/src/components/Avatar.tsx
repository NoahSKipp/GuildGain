import React from 'react';
import { resolveAvatarUrl } from '../lib/format';

interface AvatarProps {
  name: string;
  avatarUrl?: string | null;
  size?: number;
}

export const Avatar: React.FC<AvatarProps> = ({ name, avatarUrl, size = 36 }) => {
  const resolved = resolveAvatarUrl(avatarUrl);
  if (resolved) {
    return (
      <img
        src={resolved}
        alt={name}
        className="rounded-full object-cover border border-hairline bg-subtle shrink-0"
        style={{ width: size, height: size }}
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
      className="rounded-full border border-hairline bg-subtle text-ink-secondary flex items-center justify-center shrink-0 tabular-mono font-medium select-none"
      style={{
        width: size,
        height: size,
        fontSize: Math.max(11, Math.round(size * 0.34)),
      }}
      aria-hidden="true"
    >
      {initials}
    </div>
  );
};
