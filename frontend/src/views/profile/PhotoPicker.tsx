import { useRef, useState } from "react";
import { CButton, CSpinner } from "@coreui/react";
import API from "../../api/axios";
import { getApiErrorMessage } from "../../api/errors";
import { announcePhotoChange, useProfilePhoto } from "../../components/profile-photo";
import UserAvatar from "../../components/UserAvatar";
import { useToast } from "../../components/toast-context";
import { shrinkImage } from "../../utils/shrinkImage";

// The backend takes 2 MB; a larger original is fine because it is made smaller first.
const MAX_ORIGINAL = 10 * 1024 * 1024;

/** Shows the user's picture or initials and lets them choose or remove it. */
export default function PhotoPicker({ name }: { name: string }) {
  const toast = useToast();
  const photo = useProfilePhoto();
  const input = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const run = async (action: () => Promise<unknown>, done: string) => {
    setBusy(true);
    setError("");
    try {
      await action();
      announcePhotoChange();
      toast.success(done);
    } catch (err) {
      setError(getApiErrorMessage(err, "Could not change the picture. Please try again."));
    } finally {
      setBusy(false);
    }
  };

  const choose = (file: File | undefined) => {
    if (!file) return;
    if (!["image/jpeg", "image/png"].includes(file.type)) {
      setError("Choose a JPEG or PNG picture");
      return;
    }
    if (file.size > MAX_ORIGINAL) {
      setError("Choose a picture under 10 MB");
      return;
    }
    run(async () => {
      const form = new FormData();
      form.append("file", await shrinkImage(file), "photo.jpg");
      await API.put("/profile/photo", form);
    }, "Picture saved");
  };

  return (
    <div className="d-flex align-items-center gap-3 mb-3">
      <UserAvatar photo={photo} name={name} size={80} />
      <div>
        <div className="d-flex flex-wrap gap-2">
          <CButton color="primary" variant="outline" size="sm" disabled={busy}
            onClick={() => input.current?.click()}>
            {busy ? <CSpinner size="sm" /> : photo ? "Change picture" : "Add picture"}
          </CButton>
          {photo && (
            <CButton color="danger" variant="outline" size="sm" disabled={busy}
              onClick={() => run(() => API.delete("/profile/photo"), "Picture removed")}>
              Remove
            </CButton>
          )}
        </div>
        <small className="d-block text-muted mt-1">JPEG or PNG</small>
        {error && <div className="text-danger small" role="alert">{error}</div>}
      </div>
      <input
        ref={input}
        type="file"
        accept="image/jpeg,image/png"
        className="d-none"
        aria-label="Choose a picture"
        onChange={(e) => {
          choose(e.target.files?.[0]);
          // So that choosing the same file again is noticed.
          e.target.value = "";
        }}
      />
    </div>
  );
}
