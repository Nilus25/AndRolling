export function TmdbLogo({ className = 'h-3.5 w-auto' }: { className?: string }) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 144 23.82"
      className={className}
      aria-hidden="true"
    >
      <defs>
        <linearGradient id="tmdb-logo-gradient" x1="0%" y1="0%" x2="100%" y2="0%">
          <stop offset="0%" stopColor="#90CEA1" />
          <stop offset="56%" stopColor="#3CBEC9" />
          <stop offset="100%" stopColor="#00B3E5" />
        </linearGradient>
      </defs>
      <path
        fill="url(#tmdb-logo-gradient)"
        fillRule="evenodd"
        d="M51.14,23.51h4.18V3.68h6.72V0H44.42V3.68h6.72ZM74.31,0H68.67V23.51h5.64V8.57l5.33,9.79h3l5.33-9.79V23.51h5.64V0H88L81.14,12.71ZM100.2,23.51h7.6c6.5,0,10.6-4.6,10.6-11.75C118.4,4.6,114.3,0,107.8,0h-7.6Zm4.37-3.68V3.68h3.15c4.05,0,6.25,2.95,6.25,8.08s-2.2,8.07-6.25,8.07ZM125.04,23.51h7.74c5.17,0,8.52-2.29,8.52-6.51,0-2.85-1.56-5-4.38-5.73,2.24-.81,3.47-2.67,3.47-5,0-4-3.13-6.24-8-6.24h-7.35Zm4.37-19.83h2.85c2.22,0,3.62,1.11,3.62,2.92s-1.4,2.92-3.62,2.92h-2.85Zm0,9.43h3.27c2.47,0,4,1.2,4,3.22s-1.58,3.26-4,3.26h-3.27Z"
      />
      <rect fill="url(#tmdb-logo-gradient)" x="0" y="3.52" width="35.33" height="16.78" rx="8.39" />
    </svg>
  );
}
