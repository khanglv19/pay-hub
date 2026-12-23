import type { ReactNode } from "react";

export type Column = { label: string; numeric?: boolean };

/** Bảng của khu vận hành. Cột tiền căn phải để so được bằng mắt. */
export function Table({ columns, empty, rows }: { columns: Column[]; empty: string; rows: { key: string | number; cells: ReactNode[] }[] }) {
  if (rows.length === 0) return <p className="rounded-xl bg-white p-6 text-muted">{empty}</p>;
  return (
    <div className="overflow-x-auto rounded-xl bg-white">
      <table className="w-full text-sm">
        <thead>
          <tr className="border-b border-line text-left text-muted">
            {columns.map((column) => (
              <th key={column.label} scope="col" className={`px-4 py-3 font-medium whitespace-nowrap ${column.numeric ? "text-right" : ""}`}>
                {column.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {rows.map((row) => (
            <tr key={row.key}>
              {row.cells.map((cell, i) => (
                <td key={columns[i].label} className={`px-4 py-3 align-top ${columns[i].numeric ? "text-right whitespace-nowrap tabular-nums" : ""}`}>
                  {cell}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
