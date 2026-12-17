import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { CButton, CDropdown, CDropdownMenu, CDropdownToggle } from "@coreui/react";
import { cilBell, cilCheckAlt } from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import { useMessaging } from "../messaging/context";
import { timeAgo } from "../utils/format";
import { fetchNotifications, markNotificationsRead, type AppNotification, type NotificationPage } from "./api";

/** The bell in the header: how many things are new, and the list when it is opened. */
export default function NotificationBell() {
  const navigate = useNavigate();
  const { subscribe } = useMessaging();
  const [items, setItems] = useState<AppNotification[]>([]);
  const [unread, setUnread] = useState(0);
  const [failed, setFailed] = useState(false);

  const show = useCallback((page: NotificationPage) => {
    setItems(page.content);
    setUnread(page.unread);
    setFailed(false);
  }, []);

  // The bell is a convenience: if it cannot load, the rest of the page still works.
  const load = useCallback(
    () => fetchNotifications().then(show).catch(() => setFailed(true)),
    [show],
  );

  useEffect(() => {
    let cancelled = false;
    fetchNotifications()
      .then((page) => {
        if (!cancelled) show(page);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      });
    return () => {
      cancelled = true;
    };
  }, [show]);

  // "notification" is a new one; "ready" follows every reconnect, when some may have been missed.
  useEffect(
    () => subscribe((event) => {
      if (event.name === "notification" || event.name === "ready") void load();
    }),
    [subscribe, load],
  );

  const open = async (item: AppNotification) => {
    if (!item.read) {
      setItems((list) => list.map((n) => (n.id === item.id ? { ...n, read: true } : n)));
      setUnread((count) => Math.max(0, count - 1));
      markNotificationsRead([item.id]).catch(() => void load());
    }
    if (item.link) navigate(item.link);
  };

  const readAll = async () => {
    setItems((list) => list.map((n) => ({ ...n, read: true })));
    setUnread(0);
    try {
      await markNotificationsRead();
    } catch {
      void load();
    }
  };

  return (
    <CDropdown variant="nav-item" alignment="end" onShow={() => void load()}>
      <CDropdownToggle
        caret={false}
        className="position-relative px-2"
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : "Notifications"}
      >
        <CIcon icon={cilBell} size="lg" />
        {unread > 0 && (
          <span className="notification-badge badge rounded-pill bg-danger" aria-hidden="true">
            {unread > 99 ? "99+" : unread}
          </span>
        )}
      </CDropdownToggle>
      <CDropdownMenu className="notification-menu p-0">
        <div className="d-flex align-items-center justify-content-between px-3 py-2 border-bottom">
          <strong>Notifications</strong>
          {unread > 0 && (
            <CButton color="link" size="sm" className="p-0" onClick={readAll}>
              <CIcon icon={cilCheckAlt} className="me-1" />
              Mark all as read
            </CButton>
          )}
        </div>
        <div className="notification-list">
          {items.length === 0 ? (
            <p className="text-body-secondary text-center small my-4 px-3">
              {failed ? "Notifications could not be loaded." : "You are all caught up."}
            </p>
          ) : (
            items.map((item) => (
              <button
                key={item.id}
                type="button"
                className={"notification-item dropdown-item" + (item.read ? "" : " unread")}
                onClick={() => open(item)}
              >
                <span className="d-flex justify-content-between gap-2">
                  <span className="fw-semibold">{item.title}</span>
                  <small className="text-body-secondary text-nowrap">{timeAgo(item.createdAt)}</small>
                </span>
                <span className="d-block small text-body-secondary text-wrap">{item.body}</span>
              </button>
            ))
          )}
        </div>
      </CDropdownMenu>
    </CDropdown>
  );
}
