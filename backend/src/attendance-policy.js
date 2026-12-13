const crypto = require("node:crypto");

function createAttendanceToken() {
  return crypto.randomBytes(32).toString("base64url");
}

function hashAttendanceToken(token) {
  return crypto.createHash("sha256").update(token).digest("hex");
}

function parseAttendanceQr(payload) {
  if (typeof payload !== "string" || payload.length > 180) return null;
  const parts = payload.split("|");
  if (parts.length !== 3 || parts[0] !== "BMWATT" ||
      !/^[0-9a-f-]{36}$/i.test(parts[1]) ||
      !/^[A-Za-z0-9_-]{40,50}$/.test(parts[2])) return null;
  return { sessionId: parts[1], token: parts[2] };
}

module.exports = { createAttendanceToken, hashAttendanceToken, parseAttendanceQr };
