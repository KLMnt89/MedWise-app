export function isToday(value) {
  return Boolean(value) && new Date(value).toDateString() === new Date().toDateString();
}

export function formatDate(value) {
  const date = new Date(value);
  const sameYear = date.getFullYear() === new Date().getFullYear();
  return date.toLocaleDateString(undefined, { month: 'short', day: 'numeric', ...(sameYear ? {} : { year: 'numeric' }) });
}

export function formatTime(value) {
  return new Date(value).toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
}

/** "Today", "Yesterday" or a date. */
export function formatDay(value) {
  if (isToday(value)) return 'Today';
  const yesterday = new Date();
  yesterday.setDate(yesterday.getDate() - 1);
  return new Date(value).toDateString() === yesterday.toDateString() ? 'Yesterday' : formatDate(value);
}
