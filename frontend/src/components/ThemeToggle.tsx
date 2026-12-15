import { cilMoon, cilSun } from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import { useTheme } from "./useTheme";

/** A header button that switches between the light and the dark theme. */
export default function ThemeToggle({ className = "" }: { className?: string }) {
  const { theme, toggle } = useTheme();
  const next = theme === "dark" ? "light" : "dark";

  return (
    <button
      type="button"
      className={`btn btn-link text-body-secondary p-1 ${className}`}
      aria-label={`Switch to ${next} theme`}
      title={`Switch to ${next} theme`}
      onClick={toggle}
    >
      <CIcon icon={theme === "dark" ? cilSun : cilMoon} size="lg" />
    </button>
  );
}
