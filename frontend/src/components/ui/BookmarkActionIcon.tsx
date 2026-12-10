import { BookmarkCheck, BookmarkMinus, BookmarkPlus } from 'lucide-react';

interface BookmarkActionIconProps {
  inList: boolean;
  showMinusOnHover?: boolean;
  className?: string;
}

export function BookmarkActionIcon({
  inList,
  showMinusOnHover = false,
  className = 'h-3.5 w-3.5',
}: BookmarkActionIconProps) {
  if (!inList) {
    return <BookmarkPlus className={className} aria-hidden="true" />;
  }
  if (!showMinusOnHover) {
    return <BookmarkCheck className={className} aria-hidden="true" />;
  }
  return (
    <>
      <BookmarkCheck
        className={`${className} group-hover/bm:hidden group-focus-visible/bm:hidden`}
        aria-hidden="true"
      />
      <BookmarkMinus
        className={`hidden ${className} group-hover/bm:block group-focus-visible/bm:block`}
        aria-hidden="true"
      />
    </>
  );
}
