/** "Nadia Karim" is NK and "demo.hr" is DH; an email address counts only up to the @. */
export function initialsOf(name: string): string {
  return name
    .split("@")[0]
    .split(/[\s._-]+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join("");
}
