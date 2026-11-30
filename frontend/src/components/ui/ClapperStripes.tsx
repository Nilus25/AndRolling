const CLAPPER_STRIPES = [0, 1, 2] as const;

interface ClapperStripesProps {
  direction: 'top' | 'bottom';
}

export function ClapperStripes({ direction }: ClapperStripesProps) {
  const skewClass =
    direction === 'top' ? 'origin-bottom skew-x-[32deg]' : 'origin-top -skew-x-[32deg]';

  return (
    <div
      aria-hidden="true"
      className="pointer-events-none absolute inset-y-0 left-[305px] right-[135px] hidden overflow-hidden md:flex items-stretch justify-center"
    >
      <div className={`flex h-full gap-10 ${skewClass}`}>
        {CLAPPER_STRIPES.map((idx) => (
          <div key={idx} className="h-full w-[72px] shrink-0 bg-[#D946EF]/22" />
        ))}
      </div>
    </div>
  );
}
