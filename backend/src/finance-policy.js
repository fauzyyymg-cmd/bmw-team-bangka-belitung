function resolveFinanceBranchScope(role, tokenBranchId, requestedBranchId) {
  if (role === "BRANCH") return tokenBranchId || null;
  if (role === "CENTRAL") return requestedBranchId || null;
  return null;
}

function getDuesStatus(amountDue, amountPaid) {
  const due = Number(amountDue);
  const paid = Number(amountPaid);
  if (!Number.isFinite(due) || !Number.isFinite(paid) || due < 0 || paid < 0 || paid > due) {
    throw new RangeError("Invalid dues amounts");
  }
  if (paid === due) return "PAID";
  if (paid > 0) return "PARTIAL";
  return "UNPAID";
}

function canRecordPayment(amountDue, amountPaid, paymentAmount) {
  const due = Number(amountDue);
  const paid = Number(amountPaid);
  return Number.isSafeInteger(paymentAmount) && paymentAmount > 0 &&
    Number.isFinite(due) && Number.isFinite(paid) &&
    due >= 0 && paid >= 0 && paid <= due && paid + paymentAmount <= due;
}

function isDuesAdjustmentValid(standardAmount, requestedAmount, reason) {
  if (requestedAmount === undefined || requestedAmount === standardAmount) return true;
  return Number.isSafeInteger(requestedAmount) && requestedAmount >= 0 &&
    typeof reason === "string" && reason.trim().length > 0 && reason.trim().length <= 300;
}

module.exports = {
  resolveFinanceBranchScope,
  getDuesStatus,
  canRecordPayment,
  isDuesAdjustmentValid
};
