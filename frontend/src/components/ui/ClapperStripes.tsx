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
      className="pointer-events-none absolute inset-y-0 left-[350px] right-[155px] hidden overflow-hidden px-12 md:flex items-stretch"
    >
      <div className={`flex h-full w-full gap-10 ${skewClass}`}>
        {CLAPPER_STRIPES.map((idx) => (
          <div key={idx} className="h-full flex-1 bg-[#D946EF]/22" />
        ))}
      </div>
    </div>
  );
}
