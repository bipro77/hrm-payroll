import { initialsOf } from "../utils/initials";

/** A user's picture, or their initials while they have none. Decorative: the name is beside it. */
export default function UserAvatar({ photo, name, size }: { photo: string | null; name: string; size: number }) {
  const style = { width: size, height: size };

  if (photo) {
    return <img src={photo} alt="" className="rounded-circle flex-shrink-0" style={style} />;
  }
  return (
    <span className="avatar-initials" aria-hidden="true" style={{ ...style, fontSize: size * 0.38 }}>
      {initialsOf(name)}
    </span>
  );
}
