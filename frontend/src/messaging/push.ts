import API from "../api/axios";
import { fromBase64 } from "./crypto";

export const pushSupported = () =>
  typeof navigator !== "undefined" && "serviceWorker" in navigator && "PushManager" in globalThis;

export async function enablePush(): Promise<string> {
  if (!pushSupported()) return "This browser does not support notifications.";
  const { publicKey } = (await API.get<{ publicKey: string | null }>("/push/config")).data;
  if ((await Notification.requestPermission()) !== "granted") return "Notifications were not allowed.";
  if (!publicKey) return "Notifications are on while the app is open. Push is not set up on this server.";

  const registration = await navigator.serviceWorker.register("/sw.js");
  await navigator.serviceWorker.ready;
  const subscription = await registration.pushManager.subscribe({
    userVisibleOnly: true,
    applicationServerKey: fromBase64(publicKey.replace(/-/g, "+").replace(/_/g, "/")),
  });
  const keys = subscription.toJSON().keys ?? {};
  await API.post("/push/subscribe", { endpoint: subscription.endpoint, p256dh: keys.p256dh, auth: keys.auth });
  return "Notifications are on for this browser.";
}

export async function disablePush(): Promise<void> {
  if (!pushSupported()) return;
  const registration = await navigator.serviceWorker.getRegistration("/sw.js");
  const subscription = await registration?.pushManager.getSubscription();
  if (!subscription) return;
  await API.post("/push/unsubscribe", { endpoint: subscription.endpoint });
  await subscription.unsubscribe();
}
