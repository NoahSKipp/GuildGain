import React from 'react';

export const LedgerRowSkeleton: React.FC<{ count?: number }> = ({ count = 4 }) => (
  <div className="divide-y divide-hairline" aria-hidden="true">
    {Array.from({ length: count }).map((_, i) => (
      <div key={i} className="py-3.5 px-4 flex items-center justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0 flex-1">
          <div className="gg-skeleton h-8 w-8 rounded-full shrink-0" />
          <div className="space-y-2 flex-1 max-w-[200px]">
            <div className="gg-skeleton h-3.5 w-3/4 rounded-sm" />
            <div className="gg-skeleton h-2.5 w-1/2 rounded-sm" />
          </div>
        </div>
        <div className="gg-skeleton h-3.5 w-16 rounded-sm shrink-0" />
      </div>
    ))}
  </div>
);

export const DashboardSkeleton: React.FC = () => (
  <div className="space-y-6" aria-label="Loading dashboard" aria-busy="true">
    <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
      <div className="space-y-2">
        <div className="gg-skeleton h-3 w-32 rounded-sm" />
        <div className="gg-skeleton h-7 w-40 rounded-sm" />
      </div>
      <div className="flex items-center gap-2">
        <div className="gg-skeleton h-9 w-28 rounded-md" />
        <div className="gg-skeleton h-9 w-32 rounded-md" />
      </div>
    </div>

    <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
      <div className="space-y-6">
        <div className="gg-panel p-6 space-y-6">
          <div className="flex items-start justify-between gap-4">
            <div className="space-y-2 flex-1">
              <div className="gg-skeleton h-3 w-28 rounded-sm" />
              <div className="gg-skeleton h-6 w-56 rounded-sm" />
            </div>
            <div className="gg-skeleton h-6 w-20 rounded-sm" />
          </div>
          <div className="flex items-center gap-6">
            <div className="gg-skeleton h-[128px] w-[128px] rounded-full shrink-0" />
            <div className="space-y-2.5 flex-1">
              <div className="gg-skeleton h-8 w-44 rounded-sm" />
              <div className="gg-skeleton h-3.5 w-32 rounded-sm" />
              <div className="flex gap-2 pt-2">
                <div className="gg-skeleton h-9 w-28 rounded-md" />
                <div className="gg-skeleton h-9 w-24 rounded-md" />
              </div>
            </div>
          </div>
          <div className="border-t border-hairline pt-4">
            <LedgerRowSkeleton count={3} />
          </div>
        </div>
      </div>

      <div className="space-y-6">
        <div className="gg-panel p-5 space-y-3">
          <div className="gg-skeleton h-3 w-24 rounded-sm" />
          <div className="gg-skeleton h-2 w-full rounded-full" />
          <div className="gg-skeleton h-3 w-36 rounded-sm" />
        </div>
        <div className="gg-panel overflow-hidden">
          <div className="px-4 py-3 border-b border-hairline">
            <div className="gg-skeleton h-3 w-28 rounded-sm" />
          </div>
          <LedgerRowSkeleton count={4} />
        </div>
      </div>
    </div>
  </div>
);

export const CompetitionDetailSkeleton: React.FC = () => (
  <div className="space-y-5" aria-label="Loading competition" aria-busy="true">
    <div className="gg-skeleton h-8 w-32 rounded-md" />
    <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
      <div className="gg-panel overflow-hidden">
        <div className="p-6 space-y-4 border-b border-hairline">
          <div className="gg-skeleton h-3 w-24 rounded-sm" />
          <div className="gg-skeleton h-7 w-64 rounded-sm" />
          <div className="gg-skeleton h-4 w-3/4 rounded-sm" />
        </div>
        <LedgerRowSkeleton count={5} />
      </div>
      <div className="gg-panel p-5 space-y-4">
        <div className="gg-skeleton h-3 w-28 rounded-sm" />
        <div className="gg-skeleton h-12 w-full rounded-md" />
        <div className="gg-skeleton h-12 w-full rounded-md" />
        <div className="gg-skeleton h-10 w-full rounded-md" />
      </div>
    </div>
  </div>
);

export const GuildDetailSkeleton: React.FC = () => (
  <div className="space-y-5" aria-label="Loading guild" aria-busy="true">
    <div className="gg-skeleton h-8 w-24 rounded-md" />
    <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,65fr)_minmax(0,35fr)] gap-6 items-start">
      <div className="gg-panel overflow-hidden">
        <div className="p-6 flex items-center gap-4 border-b border-hairline">
          <div className="gg-skeleton h-14 w-14 rounded-full shrink-0" />
          <div className="space-y-2 flex-1">
            <div className="gg-skeleton h-6 w-48 rounded-sm" />
            <div className="gg-skeleton h-3.5 w-64 rounded-sm" />
          </div>
        </div>
        <LedgerRowSkeleton count={5} />
      </div>
      <div className="gg-panel p-5 space-y-4">
        <div className="gg-skeleton h-3 w-24 rounded-sm" />
        <div className="gg-skeleton h-10 w-full rounded-md" />
        <div className="gg-skeleton h-10 w-full rounded-md" />
      </div>
    </div>
  </div>
);
