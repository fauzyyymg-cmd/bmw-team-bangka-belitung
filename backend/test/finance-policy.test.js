const test = require("node:test");
const assert = require("node:assert/strict");
const {
  resolveFinanceBranchScope,
  getDuesStatus,
  canRecordPayment,
  isDuesAdjustmentValid
} = require("../src/finance-policy");

test("Branch finance scope always comes from authenticated session", () => {
  assert.equal(resolveFinanceBranchScope("BRANCH", "branch-a", "branch-b"), "branch-a");
  assert.equal(resolveFinanceBranchScope("CENTRAL", null, "branch-b"), "branch-b");
  assert.equal(resolveFinanceBranchScope("COACH", "branch-a", null), null);
});

test("Dues status distinguishes unpaid, partial and paid", () => {
  assert.equal(getDuesStatus(50000, 0), "UNPAID");
  assert.equal(getDuesStatus(50000, 10000), "PARTIAL");
  assert.equal(getDuesStatus(50000, 50000), "PAID");
});

test("Payments cannot exceed remaining dues", () => {
  assert.equal(canRecordPayment(50000, 10000, 40000), true);
  assert.equal(canRecordPayment(50000, 10000, 40001), false);
  assert.equal(canRecordPayment(50000, 0, -1), false);
  assert.equal(canRecordPayment(50000, 0, 0), false);
});

test("An individual dues adjustment requires a reason", () => {
  assert.equal(isDuesAdjustmentValid(50000, 50000, null), true);
  assert.equal(isDuesAdjustmentValid(50000, 30000, "Keringanan"), true);
  assert.equal(isDuesAdjustmentValid(50000, 30000, ""), false);
  assert.equal(isDuesAdjustmentValid(50000, -1, "Alasan"), false);
});
