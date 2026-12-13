const MEMBER_ROLES = Object.freeze(["CENTRAL", "BRANCH", "COACH", "ATHLETE"]);
const MEMBER_CATEGORIES = Object.freeze(["ATHLETE", "COACH", "STAFF"]);

function canReadMemberDirectory(role) {
  return MEMBER_ROLES.includes(role);
}

function memberQueryScope({ role, branchId, userId, requestedBranchId }) {
  if (!canReadMemberDirectory(role)) return { allowed: false, reason: "ROLE_FORBIDDEN" };
  if (role === "ATHLETE") return userId ? { allowed: true, userId } : { allowed: false, reason: "ACCOUNT_LINK_REQUIRED" };
  if (role === "BRANCH" || role === "COACH") {
    return branchId ? { allowed: true, branchId } : { allowed: false, reason: "BRANCH_REQUIRED" };
  }
  return { allowed: true, ...(requestedBranchId ? { branchId: requestedBranchId } : {}) };
}

function canManageMembers(role) {
  return role === "CENTRAL" || role === "BRANCH";
}

function canChangeMemberStatus({ role, actorBranchId, memberBranchId }) {
  if (role === "CENTRAL") return true;
  return role === "BRANCH" && Boolean(actorBranchId) && actorBranchId === memberBranchId;
}

module.exports = {
  MEMBER_ROLES,
  MEMBER_CATEGORIES,
  canReadMemberDirectory,
  memberQueryScope,
  canManageMembers,
  canChangeMemberStatus
};
