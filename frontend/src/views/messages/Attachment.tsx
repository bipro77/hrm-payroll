import { useEffect, useState } from "react";
import { CButton } from "@coreui/react";
import { useToast } from "../../components/toast-context";
import { downloadAttachment } from "../../messaging/api";
import { decryptFile } from "../../messaging/crypto";
import type { MessagePayload } from "../../messaging/types";

/** Only formats that cannot carry script are shown inside the page. */
const INLINE_IMAGES = ["image/png", "image/jpeg", "image/gif", "image/webp"];

interface Props {
  conversationId: number;
  attachmentId: string;
  file: NonNullable<MessagePayload["f"]>;
}

async function open(conversationId: number, attachmentId: string, type: string, key: string, iv: string) {
  const data = await decryptFile(await downloadAttachment(conversationId, attachmentId), key, iv);
  const safeType = INLINE_IMAGES.includes(type) ? type : "application/octet-stream";
  return URL.createObjectURL(new Blob([data], { type: safeType }));
}

export default function Attachment({ conversationId, attachmentId, file }: Props) {
  const toast = useToast();
  const [preview, setPreview] = useState<string | null>(null);
  const { type, key, iv, name, size } = file;

  useEffect(() => {
    if (!INLINE_IMAGES.includes(type)) return;
    let url: string | null = null;
    let cancelled = false;
    open(conversationId, attachmentId, type, key, iv)
      .then((created) => {
        url = created;
        if (cancelled) URL.revokeObjectURL(created);
        else setPreview(created);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
      if (url) URL.revokeObjectURL(url);
    };
  }, [conversationId, attachmentId, type, key, iv]);

  async function save() {
    try {
      const url = await open(conversationId, attachmentId, type, key, iv);
      const link = document.createElement("a");
      link.href = url;
      link.download = name;
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 10_000);
    } catch {
      toast.error("Could not open the file");
    }
  }

  return (
    <div className="mb-1">
      {preview && <img src={preview} alt={name} className="message-image" />}
      <CButton color="link" size="sm" className="p-0 text-reset text-start" onClick={save}>
        {name} ({Math.max(1, Math.round(size / 1024))} KB)
      </CButton>
    </div>
  );
}
