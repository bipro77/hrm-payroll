import { useCallback, useState } from "react";

export type Theme = "light" | "dark";

const STORAGE_KEY = "paycore.theme";

/** Same rule as the inline script in index.html, which sets it before the first paint. */
export function readTheme(): Theme {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved === "light" || saved === "dark") return saved;
  } catch {
    // Storage can be blocked; fall back to the system setting.
  }
  return window.matchMedia?.("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

function applyTheme(theme: Theme) {
  document.documentElement.setAttribute("data-coreui-theme", theme);
}

/** The current colour theme and a function that flips it and remembers the choice. */
export function useTheme() {
  const [theme, setTheme] = useState<Theme>(readTheme);

  const toggle = useCallback(() => {
    const next: Theme = theme === "dark" ? "light" : "dark";
    applyTheme(next);
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch {
      // The choice then lasts only until the page is closed.
    }
    setTheme(next);
  }, [theme]);

  return { theme, toggle };
}
