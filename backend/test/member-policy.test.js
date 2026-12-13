const test = require("node:test");
const assert = require("node:assert/strict");
const {
  memberQueryScope,
  canManageMembers,
  canChangeMemberStatus
} = require("../src/member-policy");

test("Central can view all members or filter a branch", () => {
  assert.deepEqual(memberQueryScope({ role: "CENTRAL" }), { allowed: true });
  assert.deepEqual(memberQueryScope({ role: "CENTRAL", requestedBranchId: "branch-a" }), { allowed: true, branchId: "branch-a" });
});

test("Branch Admin and Coach are confined to their own branch", () => {
  assert.deepEqual(memberQueryScope({ role: "BRANCH", branchId: "branch-a", requestedBranchId: "branch-b" }), { allowed: true, branchId: "branch-a" });
  assert.deepEqual(memberQueryScope({ role: "COACH", branchId: "branch-a" }), { allowed: true, branchId: "branch-a" });
  assert.deepEqual(memberQueryScope({ role: "COACH" }), { allowed: false, reason: "BRANCH_REQUIRED" });
});

test("Athlete scope is limited to the linked account", () => {
  assert.deepEqual(memberQueryScope({ role: "ATHLETE", userId: "user-1", requestedBranchId: "branch-a" }), { allowed: true, userId: "user-1" });
  assert.deepEqual(memberQueryScope({ role: "ATHLETE" }), { allowed: false, reason: "ACCOUNT_LINK_REQUIRED" });
});

test("Only Central and Branch can manage member records", () => {
  assert.equal(canManageMembers("CENTRAL"), true);
  assert.equal(canManageMembers("BRANCH"), true);
  assert.equal(canManageMembers("COACH"), false);
  assert.equal(canManageMembers("ATHLETE"), false);
});

test("Branch Admin can change status only within own branch", () => {
  assert.equal(canChangeMemberStatus({ role: "CENTRAL", actorBranchId: null, memberBranchId: "branch-b" }), true);
  assert.equal(canChangeMemberStatus({ role: "BRANCH", actorBranchId: "branch-a", memberBranchId: "branch-a" }), true);
  assert.equal(canChangeMemberStatus({ role: "BRANCH", actorBranchId: "branch-a", memberBranchId: "branch-b" }), false);
  assert.equal(canChangeMemberStatus({ role: "COACH", actorBranchId: "branch-a", memberBranchId: "branch-a" }), false);
});
