import type { Config } from 'tailwindcss';

const config: Config = {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  darkMode: ['selector', '[data-theme="dark"]'],
  theme: {
    extend: {
      colors: {
        canopy: 'var(--bg-canopy)',
        canvas: 'var(--bg-canvas)',
        surface: 'var(--bg-surface)',
        subtle: 'var(--bg-subtle)',
        hover: 'var(--bg-hover)',
        hairline: 'var(--border-hairline)',
        'border-strong': 'var(--border-strong)',
        ink: 'var(--text-primary)',
        'ink-secondary': 'var(--text-secondary)',
        'ink-muted': 'var(--text-muted)',
        teal: {
          DEFAULT: 'var(--accent-teal)',
          hover: 'var(--accent-teal-hover)',
          arc: 'var(--accent-teal-arc)',
          soft: 'var(--accent-teal-soft)',
          ink: 'var(--accent-teal-ink)',
        },
        cobalt: {
          DEFAULT: 'var(--accent-cobalt)',
          bright: 'var(--accent-cobalt-bright)',
        },
        amber: {
          DEFAULT: 'var(--accent-amber)',
          arc: 'var(--accent-amber-arc)',
          soft: 'var(--accent-amber-soft)',
        },
        opponent: {
          DEFAULT: 'var(--accent-opponent)',
          soft: 'var(--accent-opponent-soft)',
        },
        error: {
          DEFAULT: 'var(--status-error)',
          soft: 'var(--status-error-soft)',
        },
      },
      fontFamily: {
        sans: ['"Plus Jakarta Sans"', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'ui-monospace', 'SFMono-Regular', 'monospace'],
      },
      borderRadius: {
        sm: '8px',
        md: '12px',
        lg: '16px',
        xl: '24px',
      },
      maxWidth: {
        app: '1120px',
      },
      transitionDuration: {
        150: '150ms',
        200: '200ms',
      },
      transitionTimingFunction: {
        out: 'cubic-bezier(0.2, 0, 0, 1)',
      },
    },
  },
  plugins: [],
};

export default config;
