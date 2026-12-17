interface BrandLogoProps {
  variant?: 'color' | 'mono-dark' | 'mono-light';
  size?: 'sm' | 'md';
}

export function BrandLogo({ variant = 'color', size = 'md' }: BrandLogoProps) {
  const imgSrc =
    variant === 'mono-light'
      ? '/brand/rally-mark-mono-light.svg'
      : variant === 'mono-dark'
        ? '/brand/rally-mark-mono-dark.svg'
        : '/brand/rally-mark-color.svg';

  const markPx = size === 'sm' ? 28 : 32;

  return (
    <span
      className={variant === 'mono-light' ? 'brand-lockup brand-lockup--light' : 'brand-lockup'}
    >
      <img src={imgSrc} alt="" width={markPx} height={markPx} aria-hidden="true" />
      <span
        className="brand-wordmark"
        style={size === 'sm' ? { fontSize: 24 } : undefined}
      >
        Rally
      </span>
    </span>
  );
}
