import API from "../api/axios";

export interface AppNotification {
  id: number;
  type: "LEAVE_REQUESTED" | "LEAVE_APPROVED" | "LEAVE_REJECTED" | "PAYSLIP_READY";
  title: string;
  body: string;
  link: string | null;
  read: boolean;
  createdAt: string;
}

export interface NotificationPage {
  content: AppNotification[];
  /** Unread in total, not only on this page: the number on the bell. */
  unread: number;
  hasMore: boolean;
}

export const fetchNotifications = async (page = 0, size = 20) =>
  (await API.get<NotificationPage>("/notifications", { params: { page, size } })).data;

/** Marks the given notifications read; with no ids, all of the user's own. */
export const markNotificationsRead = (ids?: number[]) =>
  API.post("/notifications/read", ids && ids.length > 0 ? { ids } : {});
