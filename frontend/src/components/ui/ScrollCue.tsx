import { memo } from 'react';
import { ChevronDown } from 'lucide-react';

interface ScrollCueProps {
  visible: boolean;
  fadeClassName?: string;
  iconClassName?: string;
  showIcon?: boolean;
  testId?: string;
}

export const ScrollCue = memo(function ScrollCue({
  visible,
  fadeClassName = 'pointer-events-none absolute inset-x-0 bottom-0 flex h-9 items-end justify-center bg-gradient-to-t from-[#090118] via-[#090118]/85 to-transparent pb-1.5',
  iconClassName = 'h-4 w-4 animate-bounce text-[#00E5FF]',
  showIcon = true,
  testId,
}: ScrollCueProps) {
  if (!visible) return null;
  return (
    <div aria-hidden="true" data-testid={testId} className={fadeClassName}>
      {showIcon && <ChevronDown className={iconClassName} aria-hidden="true" />}
    </div>
  );
});
