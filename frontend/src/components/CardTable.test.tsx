import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import CardTable from "./CardTable";

function Sample({ withOwner, rows }: { withOwner: boolean; rows: string[] }) {
  return (
    <CardTable>
      <table>
        <thead>
          <tr>
            {withOwner && <th>Owner</th>}
            <th>Net Pay</th>
          </tr>
        </thead>
        <tbody>
          {rows.length === 0 ? (
            <tr>
              <td colSpan={2}>Nothing here</td>
            </tr>
          ) : (
            rows.map((row) => (
              <tr key={row}>
                {withOwner && <td>Arif</td>}
                <td>{row}</td>
              </tr>
            ))
          )}
        </tbody>
      </table>
    </CardTable>
  );
}

describe("CardTable", () => {
  it("labels each cell with its column heading", () => {
    render(<Sample withOwner rows={["$100"]} />);

    expect(screen.getByText("Arif")).toHaveAttribute("data-label", "Owner");
    expect(screen.getByText("$100")).toHaveAttribute("data-label", "Net Pay");
  });

  it("relabels rows and columns that change later", () => {
    const { rerender } = render(<Sample withOwner rows={["$100"]} />);

    rerender(<Sample withOwner={false} rows={["$100", "$200"]} />);

    expect(screen.getByText("$100")).toHaveAttribute("data-label", "Net Pay");
    expect(screen.getByText("$200")).toHaveAttribute("data-label", "Net Pay");
  });

  it("leaves a full-width message unlabelled", () => {
    render(<Sample withOwner rows={[]} />);

    expect(screen.getByText("Nothing here")).not.toHaveAttribute("data-label");
  });
});
