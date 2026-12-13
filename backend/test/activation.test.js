const test = require("node:test");
const assert = require("node:assert/strict");
const { createActivationToken, hashActivationToken, isValidActivationInput } = require("../src/activation");

test("activation tokens are cryptographically random 256-bit hex strings", () => {
  const first = createActivationToken();
  const second = createActivationToken();
  assert.match(first, /^[a-f0-9]{64}$/);
  assert.match(second, /^[a-f0-9]{64}$/);
  assert.notEqual(first, second);
});

test("only a hash is suitable for database storage", () => {
  const token = createActivationToken();
  const digest = hashActivationToken(token);
  assert.match(digest, /^[a-f0-9]{64}$/);
  assert.notEqual(digest, token);
  assert.equal(hashActivationToken(token), digest);
});

test("activation requires valid token, username and a 12-character password", () => {
  const token = createActivationToken();
  assert.equal(isValidActivationInput({ activationToken: token, username: "atlet.01", password: "rahasia123456" }), true);
  assert.equal(isValidActivationInput({ activationToken: "bad", username: "atlet.01", password: "rahasia123456" }), false);
  assert.equal(isValidActivationInput({ activationToken: token, username: "ab", password: "rahasia123456" }), false);
  assert.equal(isValidActivationInput({ activationToken: token, username: "atlet.01", password: "short" }), false);
});
