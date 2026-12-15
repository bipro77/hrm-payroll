import { useCallback, useMemo, useRef, useState, type ReactNode } from "react";
import { CToast, CToastBody, CToastClose, CToaster } from "@coreui/react";
import { ToastContext, type ToastApi } from "./toast-context";

interface ToastItem {
  id: number;
  message: string;
  color: "success" | "danger";
}

/**
 * Lets any page show a confirmation such as "Employee deleted" without keeping its own alert
 * state. The message sits in a corner and fades by itself, so the page below does not jump.
 */
export default function ToastProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<ToastItem[]>([]);
  const nextId = useRef(0);

  const push = useCallback((color: ToastItem["color"], message: string) => {
    setItems((current) => [...current.slice(-2), { id: nextId.current++, message, color }]);
  }, []);

  const remove = useCallback((id: number) => {
    setItems((current) => current.filter((item) => item.id !== id));
  }, []);

  // One stable object, so pages can list it in effect dependencies without re-running.
  const api = useMemo<ToastApi>(
    () => ({
      success: (message) => push("success", message),
      error: (message) => push("danger", message),
    }),
    [push],
  );

  return (
    <ToastContext.Provider value={api}>
      {children}
      <CToaster placement="top-end" className="p-3">
        {items.map((item) => (
          <CToast
            key={item.id}
            visible
            autohide
            delay={5000}
            color={item.color}
            className="align-items-center text-white border-0"
            onClose={() => remove(item.id)}
          >
            <div className="d-flex">
              <CToastBody>{item.message}</CToastBody>
              <CToastClose className="me-2 m-auto" white />
            </div>
          </CToast>
        ))}
      </CToaster>
    </ToastContext.Provider>
  );
}
