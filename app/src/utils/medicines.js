import { formatDay, formatTime, isToday } from './dates';

export const dosesToday = (medicine) => (medicine.recentDoses ?? []).filter(isToday);

/** For use after a colon: only the first letter changes, so "AM" stays "AM". */
export const lowerFirst = (text) => text.charAt(0).toLowerCase() + text.slice(1);

/** "Taken today at 08:10", "Last taken yesterday, 21:00" or "No dose logged". */
export function doseStatus(medicine) {
  const today = dosesToday(medicine);
  if (today.length === 1) return `Taken today at ${formatTime(today[0])}`;
  if (today.length > 1) return `${today.length} doses today, last at ${formatTime(today[0])}`;
  if (medicine.lastTakenAt) {
    const day = formatDay(medicine.lastTakenAt);
    return `Last taken ${day === 'Yesterday' ? 'yesterday' : day}, ${formatTime(medicine.lastTakenAt)}`;
  }
  return 'No dose logged';
}
