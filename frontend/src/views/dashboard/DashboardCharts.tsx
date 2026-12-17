import { CCard, CCardBody, CCardHeader, CCol, CRow } from "@coreui/react";

export interface DashboardSummary {
  attendance: { date: string; present: number; workingDay: boolean }[];
  payroll: { year: number; month: number; netTotal: number }[];
}

interface Bar {
  key: string;
  label: string;
  value: number;
  text: string;
  /** What a screen reader says when the visible text is only a symbol. */
  spoken?: string;
  muted?: boolean;
}

const WEEKDAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

/** Plain CSS bars: two small charts do not justify a charting library in the bundle. */
function BarChart({ title, bars }: { title: string; bars: Bar[] }) {
  const max = Math.max(1, ...bars.map((bar) => bar.value));

  return (
    <CCard className="h-100 border-0 shadow-sm">
      <CCardHeader className="bg-transparent border-bottom py-3 fw-semibold">{title}</CCardHeader>
      <CCardBody>
        <ul className="bar-chart list-unstyled mb-0" aria-label={title}>
          {bars.map((bar) => (
            <li key={bar.key} aria-label={`${bar.label}: ${bar.spoken ?? bar.text}`}>
              <span className="bar-value" aria-hidden="true">{bar.text}</span>
              <span className="bar-track" aria-hidden="true">
                <span
                  className={bar.muted ? "bar muted" : "bar"}
                  style={{ height: `${(bar.value / max) * 100}%` }}
                />
              </span>
              <span className="bar-label" aria-hidden="true">{bar.label}</span>
            </li>
          ))}
        </ul>
      </CCardBody>
    </CCard>
  );
}

const compact = new Intl.NumberFormat("en-US", {
  style: "currency",
  currency: "USD",
  notation: "compact",
  maximumFractionDigits: 1,
});

export default function DashboardCharts({ summary }: { summary: DashboardSummary }) {
  const attendance = summary.attendance.map((day) => {
    const [year, month, date] = day.date.split("-").map(Number);
    const off = !day.workingDay && day.present === 0;
    return {
      key: day.date,
      label: WEEKDAYS[new Date(year, month - 1, date).getDay()],
      value: day.present,
      text: off ? "Off" : String(day.present),
      muted: off,
    };
  });

  const payroll = summary.payroll.map((row) => ({
    key: `${row.year}-${row.month}`,
    label: MONTHS[row.month - 1],
    value: row.netTotal,
    text: row.netTotal === 0 ? "—" : compact.format(row.netTotal),
    spoken: row.netTotal === 0 ? "no payroll" : undefined,
  }));

  return (
    <CRow className="g-3 mb-4">
      <CCol xs={12} lg={6}>
        <BarChart title="Present, last 7 days" bars={attendance} />
      </CCol>
      <CCol xs={12} lg={6}>
        <BarChart title="Net payroll, last 6 months" bars={payroll} />
      </CCol>
    </CRow>
  );
}
