const crypto = require("node:crypto");

function createActivationToken() {
  return crypto.randomBytes(32).toString("hex");
}

function hashActivationToken(token) {
  if (typeof token !== "string" || !/^[a-f0-9]{64}$/i.test(token)) {
    throw new TypeError("Invalid activation token.");
  }
  return crypto.createHash("sha256").update(token).digest("hex");
}

function isValidActivationInput({ activationToken, username, password }) {
  return typeof activationToken === "string" &&
    /^[a-f0-9]{64}$/i.test(activationToken) &&
    typeof username === "string" &&
    /^[a-zA-Z0-9._-]{3,80}$/.test(username.trim()) &&
    typeof password === "string" &&
    password.length >= 12 && password.length <= 200;
}

module.exports = { createActivationToken, hashActivationToken, isValidActivationInput };
