interface Props {
  /** Height in pixels. */
  size?: number;
  /** For dark backgrounds, such as the sidebar. */
  inverse?: boolean;
  className?: string;
}

/**
 * The PayCore mark: a shield holding a "P" with a teal core. It is decorative because the
 * product name is always written next to it. Keep public/favicon.svg in step with it.
 */
export default function Logo({ size = 32, inverse = false, className }: Props) {
  return (
    <svg
      className={className}
      viewBox="14 8 72 86"
      height={size}
      width={(size * 72) / 86}
      aria-hidden="true"
      focusable="false"
    >
      <path
        d="M50 8L86 20V48C86 70 71 85 50 94C29 85 14 70 14 48V20Z"
        fill={inverse ? "#ffffff" : "#4b49b8"}
      />
      <path
        d="M41 72V32H54A11 11 0 0 1 54 54H43"
        fill="none"
        stroke={inverse ? "#1b1a3a" : "#ffffff"}
        strokeWidth="9"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <circle cx="54" cy="43" r="3.5" fill={inverse ? "#12a594" : "#3fd6c4"} />
    </svg>
  );
}
