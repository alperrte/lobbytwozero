/**
 * Hero'nun dekoratif görseli: yalnız geometrik şekiller. Ekran okuyucudan gizlidir (`aria-hidden`) ve renkleri semantik
 * tokenlardan alır, bu yüzden açık/koyu temada kendiliğinden uyum sağlar. Gerçek oyun kapağı ya da lisanslı medya içermez.
 */
export function HeroArt() {
  return (
    <svg viewBox="0 0 480 400" role="presentation" aria-hidden="true" focusable="false" className="h-auto w-full max-w-md">
      <defs>
        <pattern id="home-dots" width="20" height="20" patternUnits="userSpaceOnUse">
          <circle cx="2" cy="2" r="1.4" className="fill-border" />
        </pattern>
        <radialGradient id="home-glow" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stopColor="var(--ltz-primary)" stopOpacity="0.28" />
          <stop offset="100%" stopColor="var(--ltz-primary)" stopOpacity="0" />
        </radialGradient>
      </defs>
      <rect width="480" height="400" fill="url(#home-dots)" opacity="0.7" />
      <circle cx="240" cy="200" r="190" fill="url(#home-glow)" />
      <circle cx="240" cy="200" r="150" className="fill-none stroke-border" strokeWidth="1.5" />
      <circle cx="240" cy="200" r="110" className="fill-none stroke-border" strokeWidth="1.5" />
      <circle cx="240" cy="200" r="190" className="home-hero-spin fill-none stroke-primary" strokeWidth="2" strokeDasharray="6 22" strokeLinecap="round" />
      <rect x="170" y="130" width="140" height="140" rx="28" transform="rotate(45 240 200)" className="fill-surface-elevated stroke-primary" strokeWidth="2" />
      <g className="fill-primary">
        <circle cx="240" cy="160" r="9" />
        <circle cx="240" cy="240" r="9" opacity="0.45" />
        <circle cx="200" cy="200" r="9" opacity="0.45" />
        <circle cx="280" cy="200" r="9" />
      </g>
      <g className="home-hero-float" data-delay="0">
        <rect x="64" y="70" width="44" height="44" rx="12" className="fill-surface stroke-control-border" strokeWidth="1.5" />
        <path d="M78 92h16M86 84v16" className="stroke-brand-text" strokeWidth="2" strokeLinecap="round" />
      </g>
      <g className="home-hero-float" data-delay="1">
        <rect x="374" y="96" width="52" height="52" rx="14" className="fill-surface stroke-control-border" strokeWidth="1.5" />
        <circle cx="400" cy="122" r="9" className="fill-none stroke-brand-text" strokeWidth="2" />
      </g>
      <g className="home-hero-float" data-delay="2">
        <rect x="352" y="286" width="40" height="40" rx="11" className="fill-surface stroke-control-border" strokeWidth="1.5" />
        <path d="M364 314l8-14 8 14z" className="fill-none stroke-brand-text" strokeWidth="2" strokeLinejoin="round" />
      </g>
      <g className="home-hero-float" data-delay="1">
        <rect x="84" y="276" width="48" height="48" rx="13" className="fill-surface stroke-control-border" strokeWidth="1.5" />
        <rect x="98" y="290" width="20" height="20" rx="4" className="fill-none stroke-brand-text" strokeWidth="2" />
      </g>
    </svg>
  );
}
