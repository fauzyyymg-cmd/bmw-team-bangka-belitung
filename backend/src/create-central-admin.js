require("dotenv").config();
const bcrypt = require("bcryptjs");
const { Pool } = require("pg");

async function main() {
  const username = process.env.INITIAL_ADMIN_USERNAME;
  const displayName = process.env.INITIAL_ADMIN_NAME;
  const password = process.env.INITIAL_ADMIN_PASSWORD;
  if (!username || !displayName || !password || password.length < 12) {
    throw new Error("Isi INITIAL_ADMIN_USERNAME, INITIAL_ADMIN_NAME, dan INITIAL_ADMIN_PASSWORD (minimal 12 karakter) di environment.");
  }
  const pool = new Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.NODE_ENV === "production" ? { rejectUnauthorized: true } : false });
  try {
    const passwordHash = await bcrypt.hash(password, 12);
    const result = await pool.query(
      "INSERT INTO users(username, password_hash, display_name, role, branch_id) VALUES ($1, $2, $3, 'CENTRAL', NULL) RETURNING id, username, display_name, role",
      [username.trim(), passwordHash, displayName.trim()]
    );
    process.stdout.write(JSON.stringify(result.rows[0]) + "\n");
  } finally {
    await pool.end();
  }
}

main().catch(error => {
  process.stderr.write(error.message + "\n");
  process.exitCode = 1;
});
