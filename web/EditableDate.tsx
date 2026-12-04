import { useEffect, useRef, useState } from 'react';
import { CalendarDays, Keyboard } from 'lucide-react';

export function dateToDisplay(value: string) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  return match ? `${match[3]}/${match[2]}/${match[1]}` : value;
}
export function displayToDate(value: string) {
  const match = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(value);
  if (!match) return null;
  const [, day, month, year] = match;
  const date = new Date(`${year}-${month}-${day}T12:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.getUTCFullYear() === Number(year) && date.getUTCMonth() + 1 === Number(month) && date.getUTCDate() === Number(day) ? `${year}-${month}-${day}` : null;
}

export function EditableDate({ name, label, value, disabled, onChange }: { name: string; label: string; value: string; disabled: boolean; onChange: (value: string) => void }) {
  const [calendar, setCalendar] = useState(false);
  const input = useRef<HTMLInputElement>(null);
  useEffect(() => {
    if (input.current) input.current.setCustomValidity(!calendar && value && !displayToDate(dateToDisplay(value)) ? 'Enter a valid date as DD/MM/YYYY.' : '');
  }, [value, calendar]);
  return <div className="editable-date">
    <input ref={input} aria-label={label} name={name} type={calendar ? 'date' : 'text'} placeholder="DD/MM/YYYY" required disabled={disabled} value={calendar ? (/^\d{4}-\d{2}-\d{2}$/.test(value) ? value : '') : dateToDisplay(value)} maxLength={calendar ? undefined : 10} onChange={event => {
      const text = event.target.value;
      onChange(calendar ? text : displayToDate(text) || text);
    }}/>
    <button type="button" className="icon-button" disabled={disabled} aria-label={`${calendar ? 'Type date' : 'Use calendar'} for ${label.toLowerCase()}`} title={calendar ? 'Type date instead' : 'Choose from calendar'} onClick={() => setCalendar(!calendar)}>{calendar ? <Keyboard size={19}/> : <CalendarDays size={19}/>}</button>
  </div>;
}
