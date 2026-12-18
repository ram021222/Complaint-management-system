const AWAITING_ACTION_STATUSES = new Set(["OPEN", "REOPENED", "INCOMPLETE"]);

export function countAwaitingAction(complaints) {
  return complaints.filter(complaint => AWAITING_ACTION_STATUSES.has(complaint.status)).length;
}
