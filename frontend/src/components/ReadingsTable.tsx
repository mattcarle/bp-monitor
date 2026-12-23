import type { Average, Cell, Grid } from '../api';
import { tableDate, timestamp } from '../dates';

const fmt = (a: Average | null) => (a ? `${a.systolic}/${a.diastolic}` : '–');

export function summaryText(s: Grid['summary']): string {
  return `${s.readings} reading${s.readings === 1 ? '' : 's'}, ${s.missing} missing, ${s.pending} pending`;
}

function cellClass(cell: Cell): string {
  if (cell.status === 'MISSING') return 'cell missing';
  if (cell.status === 'DUE') return 'cell due';
  if (cell.status === 'PENDING') return 'cell pending';
  return cell.extreme === 'HIGH' ? 'cell high' : cell.extreme === 'LOW' ? 'cell low' : 'cell';
}

function cellLabel(date: string, time: string, cell: Cell): string {
  const what =
    cell.status === 'ENTERED'
      ? `${cell.systolic}/${cell.diastolic}${cell.extreme === 'HIGH' ? ', highest reading' : cell.extreme === 'LOW' ? ', lowest reading' : ''}`
      : cell.status === 'MISSING' ? 'missing' : cell.status === 'DUE' ? 'due now' : 'not yet due';
  return `${tableDate(date)} ${time}: ${what}.`;
}

/** The readings: a row per day, a column per reading time, then the averages. Tap a cell to enter or change a reading. */
export default function ReadingsTable({ grid, showTimestamps, locked, onSelect }: {
  grid: Grid;
  /** a completed schedule can't be changed */
  locked?: boolean;
  showTimestamps: boolean;
  onSelect: (date: string, slot: number) => void;
}) {
  return (
    <>
      <div className="table-scroll" tabIndex={0} role="region" aria-label="Readings table">
        <table className="bp-table">
          <thead>
            <tr>
              <th scope="col" className="day"><span className="sr-only">Date</span></th>
              {grid.times.map((t) => <th scope="col" key={t}>{t}</th>)}
            </tr>
          </thead>
          <tbody>
            {grid.rows.map((row) => (
              <tr key={row.date}>
                <th scope="row" className="day">{tableDate(row.date)}</th>
                {row.cells.map((cell, slot) => (
                  <td key={slot} className={cellClass(cell)}>
                    <button type="button" disabled={locked} onClick={() => onSelect(row.date, slot)}
                            aria-label={cellLabel(row.date, grid.times[slot], cell)}>
                      {cell.status === 'ENTERED' ? `${cell.systolic}/${cell.diastolic}`
                        : cell.status === 'MISSING' ? 'Missing' : cell.status === 'DUE' ? 'Due' : '–'}
                      {showTimestamps && cell.enteredAt && <small className="ts">{timestamp(cell.enteredAt)}</small>}
                    </button>
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr className="avg">
              <th scope="row" className="day">Average</th>
              {grid.averages.map((a, i) => <td key={i}>{fmt(a)}</td>)}
            </tr>
            <tr className="avg">
              <th scope="row" className="day">Overall</th>
              <td colSpan={grid.times.length}>{fmt(grid.overall)}</td>
            </tr>
          </tfoot>
        </table>
      </div>
      {grid.schedule.excludeExtremes && (
        <p className="hint">The highest and lowest readings are excluded from the average calculation.</p>
      )}
    </>
  );
}
