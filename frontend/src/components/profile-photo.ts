import { useEffect, useState } from "react";
import API from "../api/axios";

const CHANGED = "profile-photo-changed";

/** Tells every place that shows the picture to load it again. */
export const announcePhotoChange = () => window.dispatchEvent(new Event(CHANGED));

/**
 * The signed-in user's picture as an object URL, or null. It is fetched rather than linked because
 * the request needs the access token. Nothing is kept once the component is gone, so one user's
 * picture cannot be shown to the next.
 */
export function useProfilePhoto(): string | null {
  const [url, setUrl] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    let current: string | null = null;

    const show = (next: string | null) => {
      if (current) URL.revokeObjectURL(current);
      current = next;
      setUrl(next);
    };
    const load = () => {
      API.get<Blob>("/profile/photo", { responseType: "blob" })
        .then((res) => {
          if (cancelled) return;
          const picture = res.data instanceof Blob && res.data.size > 0;
          show(picture ? URL.createObjectURL(res.data) : null);
        })
        .catch(() => {
          // The initials stand in for a picture that cannot be loaded.
        });
    };

    load();
    window.addEventListener(CHANGED, load);
    return () => {
      cancelled = true;
      window.removeEventListener(CHANGED, load);
      if (current) URL.revokeObjectURL(current);
    };
  }, []);

  return url;
}
