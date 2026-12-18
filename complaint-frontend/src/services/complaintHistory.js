const DATE_TIME_FORMATTER = new Intl.DateTimeFormat("en-IN", {
  timeZone: "Asia/Kolkata",
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
  hourCycle: "h23"
});

export function buildHistoryParams(filters) {
  return {
    search: filters.search.trim(),
    category: filters.category.trim(),
    submitter: filters.submitter.trim(),
    closureRange: filters.closureRange,
    from: filters.closureRange === "CUSTOM" ? filters.from : "",
    to: filters.closureRange === "CUSTOM" ? filters.to : "",
    sort: filters.sort,
    page: filters.page,
    size: filters.size
  };
}

export function formatComplaintDateTime(value) {
  if (!value) return "Not available";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "Not available" : DATE_TIME_FORMATTER.format(date);
}
