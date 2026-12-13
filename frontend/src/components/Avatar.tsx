/** A person's initials in a circle, followed by the name. */
export default function PersonName({ name }: { name: string }) {
  const initials = name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join("");

  return (
    <span className="d-inline-flex align-items-center gap-2">
      <span className="avatar-initials" aria-hidden="true">{initials}</span>
      {name}
    </span>
  );
}
