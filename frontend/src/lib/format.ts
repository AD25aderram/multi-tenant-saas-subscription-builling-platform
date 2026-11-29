import type { Interval } from '../api';

const digits = (currency: string) =>
  new Intl.NumberFormat('en-US', { style: 'currency', currency }).resolvedOptions().maximumFractionDigits ?? 2;

export function money(amountMinor: number, currency: string) {
  return new Intl.NumberFormat('en-US', { style: 'currency', currency }).format(amountMinor / 10 ** digits(currency));
}

const day = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
const shortDay = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
const dayTime = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });
export const date = (value: string) => day.format(new Date(value));
export const dateShort = (value: string) => shortDay.format(new Date(value));
export const dateTime = (value: string) => dayTime.format(new Date(value));

const UNIT: Record<Interval, [string, string]> = {
  DAILY: ['Daily', 'days'], WEEKLY: ['Weekly', 'weeks'], MONTHLY: ['Monthly', 'months'], YEARLY: ['Yearly', 'years'],
};
export const cadence = (interval: Interval, count: number) =>
  count === 1 ? UNIT[interval][0] : `Every ${count} ${UNIT[interval][1]}`;

export const shortInvoice = (number: string) => (number.length > 14 ? number.slice(0, 12) : number);

export const humanize = (code: string) => {
  const words = code.replace(/_/g, ' ').toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
};

/** <input type="datetime-local"> value for a Date, in the browser's timezone. */
export const toLocalInput = (value: Date) =>
  new Date(value.getTime() - value.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
