import { useLayoutEffect, useRef, type ReactNode } from "react";

/**
 * Shows the table inside it as one card per row on phones (see `.card-table` in theme.css).
 * Each cell is labelled with its column heading, read from the rendered table so that columns
 * shown only to some roles keep the right label.
 */
export default function CardTable({ children }: { children: ReactNode }) {
  const wrapper = useRef<HTMLDivElement>(null);

  // No dependency list: rows and columns can change on any render.
  useLayoutEffect(() => {
    const table = wrapper.current?.querySelector("table");
    if (!table) return;

    const headings = Array.from(table.querySelectorAll("thead th"), (th) => th.textContent ?? "");
    table.querySelectorAll<HTMLTableCellElement>("tbody tr > td").forEach((cell) => {
      // A spanning cell is a message such as "No records found", not a value of one column.
      if (cell.colSpan === 1) cell.dataset.label = headings[cell.cellIndex] ?? "";
    });
  });

  return (
    <div ref={wrapper} className="card-table">
      {children}
    </div>
  );
}
