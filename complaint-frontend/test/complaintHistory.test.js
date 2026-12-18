import test from "node:test";
import assert from "node:assert/strict";
import { buildHistoryParams, formatComplaintDateTime } from "../src/services/complaintHistory.js";
import { countAwaitingAction } from "../src/services/dashboardSummary.js";
import {
  authenticationErrorMessage,
  buildComplaintPayload,
  COMPLAINT_CATEGORIES,
  isBcryptCompatiblePassword,
  isStrongPassword
} from "../src/services/complaintForm.js";

test("history request includes combined filters and pagination", () => {
  assert.deepEqual(buildHistoryParams({
    search: "  sink leak ",
    category: "  __OTHER__ ",
    submitter: " staff@example.test ",
    closureRange: "CUSTOM",
    from: "2026-12-01",
    to: "2026-12-15",
    sort: "UPDATED_ASC",
    page: 2,
    size: 25
  }), {
    search: "sink leak",
    category: "__OTHER__",
    submitter: "staff@example.test",
    closureRange: "CUSTOM",
    from: "2026-12-01",
    to: "2026-12-15",
    sort: "UPDATED_ASC",
    page: 2,
    size: 25
  });
});

test("history date filters omit stale custom dates outside custom range", () => {
  const params = buildHistoryParams({
    search: "", category: "", submitter: "", closureRange: "TODAY",
    from: "2026-12-01", to: "2026-12-15", sort: "CLOSED_DESC", page: 0, size: 10
  });
  assert.equal(params.from, "");
  assert.equal(params.to, "");
});

test("UTC and offset timestamps format in Asia/Kolkata and invalid values are safe", () => {
  assert.equal(formatComplaintDateTime("2026-12-16T07:08:41Z"), "16/12/2026, 12:38:41");
  assert.equal(formatComplaintDateTime("2026-12-16T12:38:41+05:30"), "16/12/2026, 12:38:41");
  assert.equal(formatComplaintDateTime(null), "Not available");
  assert.equal(formatComplaintDateTime("invalid"), "Not available");
});

test("custom complaint categories are submitted without losing other fields", () => {
  assert.deepEqual(buildComplaintPayload({
    title: "Water leak",
    description: "Pipe leak",
    customCategory: "ignored form control"
  }, "__CUSTOM__", "  Plumbing  "), {
    title: "Water leak",
    description: "Pipe leak",
    category: "Plumbing"
  });
  assert.ok(COMPLAINT_CATEGORIES.includes("Electricity"));
});

test("password policy and login errors enforce feedback requirements", () => {
  const belowLimit = "Aa1!" + "é".repeat(33) + "x";
  const atLimit = "Aa1!" + "é".repeat(34);
  const aboveLimit = atLimit + "x";
  assert.equal(isStrongPassword("Strong!23"), true);
  assert.equal(new TextEncoder().encode(belowLimit).length, 71);
  assert.equal(new TextEncoder().encode(atLimit).length, 72);
  assert.equal(new TextEncoder().encode(aboveLimit).length, 73);
  assert.equal(isBcryptCompatiblePassword(belowLimit), true);
  assert.equal(isBcryptCompatiblePassword(atLimit), true);
  assert.equal(isBcryptCompatiblePassword(aboveLimit), false);
  assert.equal(isStrongPassword(belowLimit), true);
  assert.equal(isStrongPassword(atLimit), true);
  assert.equal(isStrongPassword(aboveLimit), false);
  assert.equal(isStrongPassword("weakpass"), false);
  assert.equal(isStrongPassword("Ab1!é".repeat(13)), false);
  assert.equal(authenticationErrorMessage({ status: 401 }), "Email or password is incorrect.");
  assert.match(authenticationErrorMessage({ message: "Network Error" }), /Check your connection/);
});

test("awaiting action counts incomplete complaints without changing other status meanings", () => {
  assert.equal(countAwaitingAction([
    { status: "OPEN" },
    { status: "REOPENED" },
    { status: "INCOMPLETE" },
    { status: "IN_PROGRESS" },
    { status: "RESOLVED" },
    { status: "CLOSED" }
  ]), 3);
});
