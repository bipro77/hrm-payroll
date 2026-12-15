import { CPlaceholder } from "@coreui/react";

interface TableSkeletonProps {
  rows?: number;
}

/**
 * Grey bars in the shape of a table while its data loads. It keeps the page the same height,
 * so nothing jumps when the rows arrive (a spinner does not).
 */
export default function TableSkeleton({ rows = 5 }: TableSkeletonProps) {
  return (
    <div role="status" aria-busy="true" aria-label="Loading">
      <CPlaceholder animation="glow" className="d-block">
        {Array.from({ length: rows }, (_, index) => (
          <CPlaceholder key={index} xs={12} className="d-block rounded mb-3" style={{ height: 28 }} />
        ))}
      </CPlaceholder>
    </div>
  );
}
