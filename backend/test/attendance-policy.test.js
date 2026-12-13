const test = require("node:test");
const assert = require("node:assert/strict");
const { createAttendanceToken, hashAttendanceToken, parseAttendanceQr } = require("../src/attendance-policy");

test("attendance QR token is unpredictable and hash is one-way storage value", () => {
  const a = createAttendanceToken();
  const b = createAttendanceToken();
  assert.equal(a.length, 43);
  assert.notEqual(a, b);
  assert.equal(hashAttendanceToken(a).length, 64);
  assert.notEqual(hashAttendanceToken(a), a);
});

test("attendance QR parser accepts only the expected three-part payload", () => {
  const id = "123e4567-e89b-12d3-a456-426614174000";
  const token = createAttendanceToken();
  assert.deepEqual(parseAttendanceQr(`BMWATT|${id}|${token}`), { sessionId: id, token });
  assert.equal(parseAttendanceQr("BMWATT|bad|token"), null);
  assert.equal(parseAttendanceQr("OTHER|123|token"), null);
});
