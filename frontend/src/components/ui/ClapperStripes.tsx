const CLAPPER_STRIPES = Array.from({ length: 14 }, (_, idx) => idx);

interface ClapperStripesProps {
  direction: 'top' | 'bottom';
}

export function ClapperStripes({ direction }: ClapperStripesProps) {
  const skewClass =
    direction === 'top' ? 'origin-bottom skew-x-[26deg]' : 'origin-top -skew-x-[26deg]';

  return (
    <div
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 overflow-hidden [mask-image:linear-gradient(to_right,transparent_0%,transparent_34%,black_58%,black_100%)]"
    >
      <div className={`flex h-full gap-9 pl-6 ${skewClass}`}>
        {CLAPPER_STRIPES.map((idx) => (
          <div key={idx} className="h-full w-7 shrink-0 bg-[#D946EF]/[0.13]" />
        ))}
      </div>
    </div>
  );
}
