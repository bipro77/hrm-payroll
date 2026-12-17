// Shows notifications while the app is closed. The text never contains message content: the server
// cannot read it.
self.addEventListener("push", (event) => {
  const data = event.data ? event.data.json() : {};
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((windows) => {
      if (windows.some((w) => w.focused)) return undefined;
      return self.registration.showNotification(data.title || "PayCore", {
        body: data.body || "You have a new notification",
        tag: data.type || "message",
        renotify: true,
        requireInteraction: data.type === "call",
        icon: "/favicon.svg",
      });
    }),
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((windows) =>
      windows.length ? windows[0].focus() : self.clients.openWindow("/messages"),
    ),
  );
});
