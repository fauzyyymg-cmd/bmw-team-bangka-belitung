require("dotenv").config();
const express = require("express");
const cors = require("cors");
const helmet = require("helmet");
const rateLimit = require("express-rate-limit");
const bcrypt = require("bcryptjs");
const jwt = require("jsonwebtoken");
const crypto = require("node:crypto");
const { Pool } = require("pg");
const { createActivationToken, hashActivationToken, isValidActivationInput } = require("./activation");
const { resolveFinanceBranchScope, getDuesStatus, canRecordPayment, isDuesAdjustmentValid } = require("./finance-policy");

const app = express();
const pool = new Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.NODE_ENV === "production" ? { rejectUnauthorized: true } : false });
const PORT = Number(process.env.PORT || 8080);
const JWT_SECRET = process.env.JWT_SECRET;

if (!JWT_SECRET || JWT_SECRET.length < 32) {
  throw new Error("JWT_SECRET wajib diisi dengan minimal 32 karakter.");
}

app.disable("x-powered-by");
app.use(helmet());
app.use(cors({ origin: process.env.CORS_ORIGIN ? process.env.CORS_ORIGIN.split(",") : false }));
app.use(express.json({ limit: "32kb" }));
app.use("/auth", rateLimit({ windowMs: 15 * 60 * 1000, limit: 10, standardHeaders: true, legacyHeaders: false }));
app.use("/registration", rateLimit({ windowMs: 15 * 60 * 1000, limit: 30, standardHeaders: true, legacyHeaders: false }));

function fail(res, status, code, message) {
  return res.status(status).json({ error: { code, message } });
}

function authenticate(req, res, next) {
  const header = req.get("authorization") || "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!token) return fail(res, 401, "AUTH_REQUIRED", "Silakan masuk terlebih dahulu.");
  try {
    req.user = jwt.verify(token, JWT_SECRET, { algorithms: ["HS256"], issuer: "bmw-team-api", audience: "bmw-team-app" });
    next();
  } catch {
    return fail(res, 401, "INVALID_TOKEN", "Sesi tidak valid atau sudah kedaluwarsa.");
  }
}

function allowRoles(...roles) {
  return (req, res, next) => roles.includes(req.user.role)
    ? next()
    : fail(res, 403, "FORBIDDEN", "Akun tidak memiliki izin untuk tindakan ini.");
}

function validText(value, max = 120) {
  return typeof value === "string" && value.trim().length > 0 && value.trim().length <= max;
}

app.get("/health", async (_req, res) => {
  try {
    await pool.query("SELECT 1");
    res.json({ status: "ok", database: "connected" });
  } catch {
    fail(res, 503, "DATABASE_UNAVAILABLE", "Database pusat belum dapat dihubungi.");
  }
});

app.post("/auth/login", async (req, res) => {
  const { username, password } = req.body || {};
  if (!validText(username, 80) || typeof password !== "string" || password.length < 1 || password.length > 200) {
    return fail(res, 400, "INVALID_CREDENTIALS", "Username dan password wajib diisi.");
  }
  try {
    const result = await pool.query(
      `SELECT u.id, u.username, u.password_hash, u.display_name, u.role, u.branch_id, u.is_active,
        b.is_active AS branch_is_active
       FROM users u LEFT JOIN branches b ON b.id=u.branch_id
       WHERE lower(u.username)=lower($1) LIMIT 1`,
      [username.trim()]
    );
    const user = result.rows[0];
    if (!user || !user.is_active || (user.branch_id && user.branch_is_active !== true) ||
        !(await bcrypt.compare(password, user.password_hash))) {
      return fail(res, 401, "LOGIN_FAILED", "Username atau password salah.");
    }
    const token = jwt.sign(
      { sub: user.id, role: user.role, branchId: user.branch_id },
      JWT_SECRET,
      { algorithm: "HS256", expiresIn: "8h", issuer: "bmw-team-api", audience: "bmw-team-app" }
    );
    return res.json({
      accessToken: token,
      expiresInSeconds: 28800,
      user: { id: user.id, username: user.username, displayName: user.display_name, role: user.role, branchId: user.branch_id }
    });
  } catch (error) {
    console.error("login_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Login belum dapat diproses.");
  }
});



function validUsername(value) {
  return typeof value === "string" && /^[a-zA-Z0-9._-]{3,80}$/.test(value.trim());
}

app.get("/branches", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  try {
    const result = req.user.role === "CENTRAL"
      ? await pool.query("SELECT id, code, name, is_active AS \"isActive\" FROM branches ORDER BY name")
      : await pool.query("SELECT id, code, name, is_active AS \"isActive\" FROM branches WHERE id=$1", [req.user.branchId]);
    res.json({ branches: result.rows });
  } catch (error) {
    console.error("branch_list_failed", error.message);
    fail(res, 500, "INTERNAL_ERROR", "Data cabang belum dapat dimuat.");
  }
});

app.post("/branches", authenticate, allowRoles("CENTRAL"), async (req, res) => {
  const { code, name } = req.body || {};
  if (typeof code !== "string" || !/^[A-Z0-9_-]{2,20}$/.test(code.trim().toUpperCase()) || !validText(name, 120)) {
    return fail(res, 400, "INVALID_BRANCH", "Kode cabang (2–20 karakter) dan nama cabang wajib valid.");
  }
  try {
    const result = await pool.query(
      "INSERT INTO branches(code, name) VALUES ($1, $2) RETURNING id, code, name, is_active AS \"isActive\"",
      [code.trim().toUpperCase(), name.trim()]
    );
    return res.status(201).json(result.rows[0]);
  } catch (error) {
    if (error.code === "23505") return fail(res, 409, "BRANCH_CODE_EXISTS", "Kode cabang sudah digunakan.");
    console.error("branch_create_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Cabang belum dapat dibuat.");
  }
});


app.patch("/branches/:id", authenticate, allowRoles("CENTRAL"), async (req, res) => {
  const { name, isActive } = req.body || {};
  if (!/^[0-9a-f-]{36}$/i.test(req.params.id) ||
      (name !== undefined && !validText(name, 120)) ||
      (isActive !== undefined && typeof isActive !== "boolean") ||
      (name === undefined && isActive === undefined)) {
    return fail(res, 400, "INVALID_BRANCH_UPDATE", "Perubahan nama atau status cabang tidak valid.");
  }
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const current = await client.query("SELECT id FROM branches WHERE id=$1 FOR UPDATE", [req.params.id]);
    if (!current.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 404, "BRANCH_NOT_FOUND", "Cabang tidak ditemukan.");
    }
    const updated = await client.query(
      `UPDATE branches SET name=COALESCE($1, name), is_active=COALESCE($2, is_active)
       WHERE id=$3 RETURNING id, code, name, is_active AS "isActive"`,
      [name === undefined ? null : name.trim(), isActive === undefined ? null : isActive, req.params.id]
    );
    if (isActive === false) {
      await client.query("DELETE FROM registration_allowed_branches WHERE branch_id=$1", [req.params.id]);
    }
    await client.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'BRANCH_UPDATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ branchId: req.params.id, name: name ?? null, isActive: isActive ?? null })]
    );
    await client.query("COMMIT");
    return res.json(updated.rows[0]);
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("branch_update_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Perubahan cabang belum dapat disimpan.");
  } finally {
    client.release();
  }
});

app.post("/branches/:id/admin", authenticate, allowRoles("CENTRAL"), async (req, res) => {
  const { username, displayName, password } = req.body || {};
  if (!/^[0-9a-f-]{36}$/i.test(req.params.id) || !validUsername(username) ||
      !validText(displayName, 120) || typeof password !== "string" || password.length < 12 || password.length > 200) {
    return fail(res, 400, "INVALID_BRANCH_ADMIN", "Cabang, username, nama tampilan, dan password minimal 12 karakter wajib valid.");
  }
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const branch = await client.query("SELECT id FROM branches WHERE id=$1 AND is_active=TRUE FOR UPDATE", [req.params.id]);
    if (!branch.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 404, "BRANCH_NOT_FOUND", "Cabang aktif tidak ditemukan.");
    }
    const duplicate = await client.query("SELECT 1 FROM users WHERE lower(username)=lower($1) LIMIT 1", [username.trim()]);
    if (duplicate.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 409, "USERNAME_TAKEN", "Username sudah digunakan.");
    }
    const passwordHash = await bcrypt.hash(password, 12);
    const created = await client.query(
      `INSERT INTO users(username, password_hash, display_name, role, branch_id)
       VALUES ($1, $2, $3, 'BRANCH', $4)
       RETURNING id, username, display_name AS "displayName", role, branch_id AS "branchId"`,
      [username.trim(), passwordHash, displayName.trim(), req.params.id]
    );
    await client.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'BRANCH_ADMIN_CREATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ branchId: req.params.id, adminUserId: created.rows[0].id, username: created.rows[0].username })]
    );
    await client.query("COMMIT");
    return res.status(201).json({ admin: created.rows[0] });
  } catch (error) {
    await client.query("ROLLBACK");
    if (error.code === "23505") return fail(res, 409, "BRANCH_ADMIN_EXISTS", "Cabang ini sudah memiliki Admin Cabang.");
    console.error("branch_admin_create_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Akun Admin Cabang belum dapat dibuat.");
  } finally {
    client.release();
  }
});

app.post("/registration/activate", async (req, res) => {
  const { activationToken, username, password } = req.body || {};
  if (!isValidActivationInput({ activationToken, username, password })) {
    return fail(res, 400, "INVALID_ACTIVATION", "Token, username (3–80 karakter), dan password minimal 12 karakter wajib valid.");
  }
  const tokenHash = hashActivationToken(activationToken);
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const found = await client.query(`
      SELECT t.id AS token_id, t.application_id, a.full_name, a.selected_branch_id
      FROM athlete_activation_tokens t
      JOIN athlete_applications a ON a.id=t.application_id
      WHERE t.token_hash=$1 AND t.used_at IS NULL AND t.expires_at > NOW()
        AND a.status='APPROVED' AND a.activated_user_id IS NULL
      FOR UPDATE OF t, a
    `, [tokenHash]);
    const activation = found.rows[0];
    if (!activation) {
      await client.query("ROLLBACK");
      return fail(res, 410, "TOKEN_INVALID_OR_EXPIRED", "Token aktivasi tidak valid, sudah digunakan, atau kedaluwarsa.");
    }
    const duplicate = await client.query("SELECT 1 FROM users WHERE lower(username)=lower($1) LIMIT 1", [username.trim()]);
    if (duplicate.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 409, "USERNAME_TAKEN", "Username sudah digunakan. Silakan pilih username lain.");
    }
    const passwordHash = await bcrypt.hash(password, 12);
    const created = await client.query(`
      INSERT INTO users(username, password_hash, display_name, role, branch_id, is_active)
      VALUES ($1, $2, $3, 'ATHLETE', $4, TRUE)
      RETURNING id, username, display_name AS "displayName", role, branch_id AS "branchId"
    `, [username.trim(), passwordHash, activation.full_name, activation.selected_branch_id]);
    await client.query(
      `INSERT INTO members(user_id, full_name, birth_date, whatsapp, branch_id, category)
       SELECT $1, a.full_name, a.birth_date, a.whatsapp, a.selected_branch_id, 'ATHLETE'
       FROM athlete_applications a WHERE a.id=$2`,
      [created.rows[0].id, activation.application_id]
    );
    await client.query("UPDATE athlete_activation_tokens SET used_at=NOW() WHERE id=$1 AND used_at IS NULL", [activation.token_id]);
    await client.query("UPDATE athlete_applications SET activated_user_id=$1 WHERE id=$2 AND activated_user_id IS NULL", [created.rows[0].id, activation.application_id]);
    await client.query(
      "INSERT INTO registration_audit(application_id, action, details) VALUES ($1, 'ACCOUNT_ACTIVATED', $2::jsonb)",
      [activation.application_id, JSON.stringify({ userId: created.rows[0].id, username: created.rows[0].username })]
    );
    await client.query("COMMIT");
    return res.status(201).json({ activated: true, user: created.rows[0], message: "Akun Atlet aktif. Silakan masuk menggunakan username dan password yang dibuat." });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("athlete_activation_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Aktivasi akun belum dapat diproses.");
  } finally {
    client.release();
  }
});

app.get("/registration/settings", async (_req, res) => {
  try {
    const result = await pool.query(`
      SELECT s.is_open, s.public_url,
        COALESCE(json_agg(json_build_object('id', b.id, 'code', b.code, 'name', b.name))
          FILTER (WHERE b.id IS NOT NULL), '[]'::json) AS branches
      FROM registration_settings s
      LEFT JOIN registration_allowed_branches a ON TRUE
      LEFT JOIN branches b ON b.id = a.branch_id AND b.is_active = TRUE
      WHERE s.singleton = TRUE
      GROUP BY s.singleton
    `);
    res.json(result.rows[0] || { is_open: false, public_url: null, branches: [] });
  } catch (error) {
    console.error("registration_settings_failed", error.message);
    fail(res, 500, "INTERNAL_ERROR", "Pengaturan pendaftaran belum dapat dimuat.");
  }
});

app.put("/registration/settings", authenticate, allowRoles("CENTRAL"), async (req, res) => {
  const { isOpen, allowedBranchIds, publicUrl } = req.body || {};
  if (typeof isOpen !== "boolean" || !Array.isArray(allowedBranchIds) ||
      allowedBranchIds.some(id => typeof id !== "string" || !/^[0-9a-f-]{36}$/i.test(id)) ||
      (publicUrl != null && (typeof publicUrl !== "string" || !publicUrl.startsWith("https://")))) {
    return fail(res, 400, "INVALID_SETTINGS", "Pengaturan pendaftaran tidak valid.");
  }
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const active = await client.query("SELECT id FROM branches WHERE id = ANY($1::uuid[]) AND is_active = TRUE", [allowedBranchIds]);
    if (active.rowCount !== new Set(allowedBranchIds).size) {
      await client.query("ROLLBACK");
      return fail(res, 400, "INVALID_BRANCH", "Ada cabang yang tidak aktif atau tidak ditemukan.");
    }
    await client.query(
      "UPDATE registration_settings SET is_open=$1, public_url=$2, updated_by=$3, updated_at=NOW() WHERE singleton=TRUE",
      [isOpen, publicUrl || null, req.user.sub]
    );
    await client.query("DELETE FROM registration_allowed_branches");
    if (allowedBranchIds.length) {
      await client.query("INSERT INTO registration_allowed_branches(branch_id) SELECT unnest($1::uuid[])", [allowedBranchIds]);
    }
    await client.query("COMMIT");
    res.json({ saved: true });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("registration_settings_update_failed", error.message);
    fail(res, 500, "INTERNAL_ERROR", "Pengaturan pendaftaran gagal disimpan.");
  } finally {
    client.release();
  }
});

app.post("/registration/applications", async (req, res) => {
  const { fullName, birthDate, whatsapp, selectedBranchId } = req.body || {};
  if (!validText(fullName, 120) || !validText(whatsapp, 30) ||
      typeof birthDate !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(birthDate) ||
      typeof selectedBranchId !== "string" || !/^[0-9a-f-]{36}$/i.test(selectedBranchId)) {
    return fail(res, 400, "INVALID_APPLICATION", "Data pendaftaran belum lengkap atau formatnya salah.");
  }
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const gate = await client.query(`
      SELECT s.is_open, b.id
      FROM registration_settings s
      JOIN registration_allowed_branches a ON TRUE
      JOIN branches b ON b.id=a.branch_id AND b.is_active=TRUE
      WHERE s.singleton=TRUE AND s.is_open=TRUE AND b.id=$1
    `, [selectedBranchId]);
    if (!gate.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 403, "REGISTRATION_CLOSED", "Pendaftaran tidak dibuka untuk cabang yang dipilih.");
    }
    const created = await client.query(`
      INSERT INTO athlete_applications(full_name, birth_date, whatsapp, selected_branch_id)
      VALUES ($1, $2::date, $3, $4)
      RETURNING id, full_name AS "fullName", selected_branch_id AS "selectedBranchId", status, created_at AS "createdAt"
    `, [fullName.trim(), birthDate, whatsapp.trim(), selectedBranchId]);
    await client.query(
      "INSERT INTO registration_audit(application_id, action, details) VALUES ($1, 'SUBMITTED', $2::jsonb)",
      [created.rows[0].id, JSON.stringify({ source: "public_registration" })]
    );
    await client.query("COMMIT");
    res.status(201).json(created.rows[0]);
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("application_submit_failed", error.message);
    fail(res, 500, "INTERNAL_ERROR", "Pengajuan belum dapat disimpan.");
  } finally {
    client.release();
  }
});

app.get("/registration/applications", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { status } = req.query;
  const params = [];
  let where = "";
  if (req.user.role === "BRANCH") {
    params.push(req.user.branchId);
    where = "WHERE a.selected_branch_id=$1";
  }
  if (typeof status === "string" && ["WAITING_BRANCH", "WAITING_CENTRAL", "APPROVED", "REJECTED"].includes(status)) {
    params.push(status);
    where += where ? " AND a.status=$2" : "WHERE a.status=$1";
  }
  try {
    const result = await pool.query(`
      SELECT a.id, a.full_name AS "fullName", a.birth_date AS "birthDate",
        a.whatsapp, a.selected_branch_id AS "selectedBranchId", b.name AS "branchName",
        a.status, a.branch_approved_at AS "branchApprovedAt",
        a.central_approved_at AS "centralApprovedAt", a.rejection_reason AS "rejectionReason",
        a.created_at AS "createdAt"
      FROM athlete_applications a JOIN branches b ON b.id=a.selected_branch_id
      ${where} ORDER BY a.created_at ASC
    `, params);
    res.json({ applications: result.rows });
  } catch (error) {
    console.error("application_list_failed", error.message);
    fail(res, 500, "INTERNAL_ERROR", "Antrean pendaftaran belum dapat dimuat.");
  }
});

app.post("/registration/applications/:id/approve", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const found = await client.query("SELECT * FROM athlete_applications WHERE id=$1 FOR UPDATE", [req.params.id]);
    const application = found.rows[0];
    if (!application) {
      await client.query("ROLLBACK");
      return fail(res, 404, "NOT_FOUND", "Pengajuan tidak ditemukan.");
    }
    let activationDelivery = null;
    if (req.user.role === "BRANCH") {
      if (String(application.selected_branch_id) !== String(req.user.branchId) || application.status !== "WAITING_BRANCH") {
        await client.query("ROLLBACK");
        return fail(res, 403, "WRONG_STAGE", "Admin Cabang hanya dapat menyetujui antrean cabangnya pada tahap pertama.");
      }
      await client.query(
        "UPDATE athlete_applications SET status='WAITING_CENTRAL', branch_approved_by=$1, branch_approved_at=NOW() WHERE id=$2",
        [req.user.sub, application.id]
      );
    } else {
      if (application.status !== "WAITING_CENTRAL" || !application.branch_approved_by || !application.branch_approved_at) {
        await client.query("ROLLBACK");
        return fail(res, 409, "BRANCH_APPROVAL_REQUIRED", "Persetujuan Admin Cabang wajib diselesaikan terlebih dahulu.");
      }
      await client.query(
        "UPDATE athlete_applications SET status='APPROVED', central_approved_by=$1, central_approved_at=NOW() WHERE id=$2",
        [req.user.sub, application.id]
      );
      const activationToken = createActivationToken();
      const tokenHash = hashActivationToken(activationToken);
      const tokenRow = await client.query(
        `INSERT INTO athlete_activation_tokens(application_id, token_hash, expires_at)
         VALUES ($1, $2, NOW() + INTERVAL '48 hours')
         ON CONFLICT (application_id) DO NOTHING
         RETURNING expires_at AS "expiresAt"`,
        [application.id, tokenHash]
      );
      if (!tokenRow.rowCount) {
        await client.query("ROLLBACK");
        return fail(res, 409, "ACTIVATION_ALREADY_ISSUED", "Token aktivasi untuk pengajuan ini sudah pernah diterbitkan.");
      }
      activationDelivery = {
        activationToken,
        expiresAt: tokenRow.rows[0].expiresAt,
        delivery: "ONE_TIME_MANUAL_HANDOFF"
      };
    }
    await client.query(
      "INSERT INTO registration_audit(application_id, actor_id, action) VALUES ($1, $2, $3)",
      [application.id, req.user.sub, req.user.role === "BRANCH" ? "BRANCH_APPROVED" : "CENTRAL_APPROVED"]
    );
    const updated = await client.query("SELECT id, status, branch_approved_at AS \"branchApprovedAt\", central_approved_at AS \"centralApprovedAt\" FROM athlete_applications WHERE id=$1", [application.id]);
    await client.query("COMMIT");
    res.json({ ...updated.rows[0], ...(activationDelivery ? { activation: activationDelivery } : {}) });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("application_approval_failed", error.message);
    fail(res, 500, "INTERNAL_ERROR", "Persetujuan belum dapat disimpan.");
  } finally {
    client.release();
  }
});

app.post("/registration/applications/:id/reject", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const reason = req.body && req.body.reason;
  if (!validText(reason, 500)) return fail(res, 400, "REASON_REQUIRED", "Alasan penolakan wajib diisi.");
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const found = await client.query("SELECT * FROM athlete_applications WHERE id=$1 FOR UPDATE", [req.params.id]);
    const application = found.rows[0];
    if (!application) {
      await client.query("ROLLBACK");
      return fail(res, 404, "NOT_FOUND", "Pengajuan tidak ditemukan.");
    }
    const isBranchStage = req.user.role === "BRANCH" &&
      String(application.selected_branch_id) === String(req.user.branchId) &&
      application.status === "WAITING_BRANCH";
    const isCentralStage = req.user.role === "CENTRAL" && application.status === "WAITING_CENTRAL";
    if (!isBranchStage && !isCentralStage) {
      await client.query("ROLLBACK");
      return fail(res, 403, "WRONG_STAGE", "Akun tidak berwenang menolak pengajuan pada tahap ini.");
    }
    await client.query(
      "UPDATE athlete_applications SET status='REJECTED', rejected_by=$1, rejection_level=$2, rejection_reason=$3 WHERE id=$4",
      [req.user.sub, req.user.role, reason.trim(), application.id]
    );
    await client.query(
      "INSERT INTO registration_audit(application_id, actor_id, action, details) VALUES ($1, $2, 'REJECTED', $3::jsonb)",
      [application.id, req.user.sub, JSON.stringify({ level: req.user.role, reason: reason.trim() })]
    );
    await client.query("COMMIT");
    res.json({ id: application.id, status: "REJECTED" });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("application_rejection_failed", error.message);
    fail(res, 500, "INTERNAL_ERROR", "Penolakan belum dapat disimpan.");
  } finally {
    client.release();
  }
});


function validUuid(value) {
  return typeof value === "string" && /^[0-9a-f-]{36}$/i.test(value);
}

function validDateOnly(value) {
  if (typeof value !== "string" || !/^\\d{4}-\\d{2}-\\d{2}$/.test(value)) return false;
  const [year, month, day] = value.split("-").map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
}

app.get("/members", authenticate, allowRoles("CENTRAL", "BRANCH", "COACH", "ATHLETE"), async (req, res) => {
  const { branchId, category, active } = req.query;
  if (category !== undefined && !["ATHLETE", "COACH", "STAFF"].includes(category)) {
    return fail(res, 400, "INVALID_CATEGORY", "Kategori anggota tidak valid.");
  }
  if (active !== undefined && !["true", "false"].includes(active)) {
    return fail(res, 400, "INVALID_STATUS", "Filter status anggota tidak valid.");
  }
  const params = [];
  const where = [];
  if (req.user.role === "ATHLETE") {
    where.push("m.user_id=$" + (params.push(req.user.sub)));
  } else if (req.user.role === "BRANCH" || req.user.role === "COACH") {
    where.push("m.branch_id=$" + (params.push(req.user.branchId)));
  } else if (branchId !== undefined) {
    if (!validUuid(branchId)) return fail(res, 400, "INVALID_BRANCH", "ID cabang tidak valid.");
    where.push("m.branch_id=$" + (params.push(branchId)));
  }
  if (category) where.push("m.category=$" + (params.push(category)));
  if (active !== undefined) where.push("m.is_active=$" + (params.push(active === "true")));
  try {
    const result = await pool.query(`
      SELECT m.id, m.user_id AS "userId", m.full_name AS "fullName",
        m.birth_date AS "birthDate", m.whatsapp, m.branch_id AS "branchId",
        b.name AS "branchName", m.category, m.gender, m.joined_year AS "joinedYear",
        m.competition_category AS "competitionCategory", m.photo_url AS "photoUrl",
        m.is_active AS "isActive", m.created_at AS "createdAt"
      FROM members m JOIN branches b ON b.id=m.branch_id
      ${where.length ? "WHERE " + where.join(" AND ") : ""}
      ORDER BY m.full_name ASC
    `, params);
    return res.json({ members: result.rows });
  } catch (error) {
    console.error("member_list_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Data anggota belum dapat dimuat.");
  }
});

app.post("/members", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { fullName, birthDate, whatsapp, branchId, category, gender, joinedYear, competitionCategory, photoUrl } = req.body || {};
  const effectiveBranchId = req.user.role === "BRANCH" ? req.user.branchId : branchId;
  if (!validText(fullName, 120) || !validText(whatsapp, 30) ||
      !validDateOnly(birthDate) ||
      !validUuid(effectiveBranchId) || !["ATHLETE", "COACH", "STAFF"].includes(category) ||
      (gender != null && !["MALE", "FEMALE"].includes(gender)) ||
      (joinedYear != null && (!Number.isInteger(joinedYear) || joinedYear < 1950 || joinedYear > new Date().getFullYear())) ||
      (competitionCategory != null && (typeof competitionCategory !== "string" || competitionCategory.length > 80)) ||
      (photoUrl != null && (typeof photoUrl !== "string" || !photoUrl.startsWith("https://") || photoUrl.length > 1000))) {
    return fail(res, 400, "INVALID_MEMBER", "Data anggota belum lengkap atau formatnya tidak valid.");
  }
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const branch = await client.query("SELECT id FROM branches WHERE id=$1 AND is_active=TRUE FOR SHARE", [effectiveBranchId]);
    if (!branch.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 400, "INVALID_BRANCH", "Cabang tidak aktif atau tidak ditemukan.");
    }
    const created = await client.query(`
      INSERT INTO members(full_name, birth_date, whatsapp, branch_id, category, gender, joined_year, competition_category, photo_url)
      VALUES ($1, $2::date, $3, $4, $5, $6, $7, $8, $9)
      RETURNING id, full_name AS "fullName", birth_date AS "birthDate", whatsapp,
        branch_id AS "branchId", category, gender, joined_year AS "joinedYear",
        competition_category AS "competitionCategory", photo_url AS "photoUrl",
        is_active AS "isActive", created_at AS "createdAt"
    `, [fullName.trim(), birthDate, whatsapp.trim(), effectiveBranchId, category, gender || null, joinedYear ?? null, competitionCategory?.trim() || null, photoUrl || null]);
    await client.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'MEMBER_CREATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ memberId: created.rows[0].id, branchId: effectiveBranchId, category })]
    );
    await client.query("COMMIT");
    return res.status(201).json({ member: created.rows[0] });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("member_create_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Data anggota belum dapat disimpan.");
  } finally {
    client.release();
  }
});


app.patch("/members/:id", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { fullName, birthDate, whatsapp, category, gender, joinedYear, competitionCategory, photoUrl } = req.body || {};
  if (!validUuid(req.params.id) || !validText(fullName, 120) || !validText(whatsapp, 30) ||
      !validDateOnly(birthDate) || !["ATHLETE", "COACH", "STAFF"].includes(category) ||
      (gender != null && !["MALE", "FEMALE"].includes(gender)) ||
      (joinedYear != null && (!Number.isInteger(joinedYear) || joinedYear < 1950 || joinedYear > new Date().getFullYear())) ||
      (competitionCategory != null && (typeof competitionCategory !== "string" || competitionCategory.length > 80)) ||
      (photoUrl != null && (typeof photoUrl !== "string" || !photoUrl.startsWith("https://") || photoUrl.length > 1000))) {
    return fail(res, 400, "INVALID_MEMBER", "Data anggota belum lengkap atau formatnya tidak valid.");
  }
  const params = [
    fullName.trim(), birthDate, whatsapp.trim(), category, gender || null,
    joinedYear ?? null, competitionCategory?.trim() || null, photoUrl || null, req.params.id
  ];
  const branchScope = req.user.role === "BRANCH" ? "AND branch_id=$10" : "";
  if (req.user.role === "BRANCH") params.push(req.user.branchId);
  try {
    const result = await pool.query(`
      UPDATE members SET full_name=$1, birth_date=$2::date, whatsapp=$3, category=$4,
        gender=$5, joined_year=$6, competition_category=$7, photo_url=$8, updated_at=NOW()
      WHERE id=$9 ${branchScope}
      RETURNING id, full_name AS "fullName", birth_date AS "birthDate", whatsapp,
        branch_id AS "branchId", category, gender, joined_year AS "joinedYear",
        competition_category AS "competitionCategory", photo_url AS "photoUrl",
        is_active AS "isActive", updated_at AS "updatedAt"
    `, params);
    if (!result.rowCount) return fail(res, 404, "MEMBER_NOT_FOUND", "Anggota tidak ditemukan pada cabang yang dapat diakses.");
    await pool.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'MEMBER_UPDATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ memberId: req.params.id })]
    );
    return res.json({ member: result.rows[0] });
  } catch (error) {
    console.error("member_update_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Data anggota belum dapat diperbarui.");
  }
});

app.get("/members/me", authenticate, allowRoles("ATHLETE", "COACH"), async (req, res) => {
  try {
    const result = await pool.query(`
      SELECT m.id, m.full_name AS "fullName", m.birth_date AS "birthDate",
        m.whatsapp, m.branch_id AS "branchId", b.name AS "branchName",
        m.category, m.gender, m.joined_year AS "joinedYear",
        m.competition_category AS "competitionCategory", m.photo_url AS "photoUrl",
        m.is_active AS "isActive"
      FROM members m JOIN branches b ON b.id=m.branch_id
      WHERE m.user_id=$1
    `, [req.user.sub]);
    if (!result.rowCount) return fail(res, 404, "PROFILE_NOT_LINKED", "Profil anggota belum terhubung ke akun ini.");
    return res.json({ member: result.rows[0] });
  } catch (error) {
    console.error("member_profile_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Profil anggota belum dapat dimuat.");
  }
});

app.patch("/members/:id/status", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { isActive } = req.body || {};
  if (!validUuid(req.params.id) || typeof isActive !== "boolean") {
    return fail(res, 400, "INVALID_MEMBER_STATUS", "ID anggota atau status tidak valid.");
  }
  try {
    const params = req.user.role === "CENTRAL"
      ? [isActive, req.params.id]
      : [isActive, req.params.id, req.user.branchId];
    const result = await pool.query(
      `UPDATE members SET is_active=$1 WHERE id=$2 ${req.user.role === "BRANCH" ? "AND branch_id=$3" : ""}
       RETURNING id, is_active AS "isActive", branch_id AS "branchId"`,
      params
    );
    if (!result.rowCount) return fail(res, 404, "MEMBER_NOT_FOUND", "Anggota tidak ditemukan pada cabang yang dapat diakses.");
    await pool.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'MEMBER_STATUS_CHANGED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ memberId: req.params.id, isActive })]
    );
    return res.json({ member: result.rows[0] });
  } catch (error) {
    console.error("member_status_update_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Status anggota belum dapat diperbarui.");
  }
});



function hashAttendanceToken(token) {
  return crypto.createHash("sha256").update(token).digest("hex");
}

app.get("/attendance/sessions", authenticate, allowRoles("CENTRAL", "BRANCH", "COACH", "ATHLETE"), async (req, res) => {
  const branchId = req.user.role === "CENTRAL" ? req.query.branchId || null : req.user.branchId;
  if (req.user.role === "CENTRAL" && branchId && !validUuid(branchId)) {
    return fail(res, 400, "INVALID_BRANCH", "ID cabang tidak valid.");
  }
  const params = [];
  const where = [];
  if (req.user.role === "ATHLETE") {
    where.push("(s.branch_id=$" + (params.push(branchId)) + " OR s.is_combined=TRUE)");
    where.push("s.is_active=TRUE");
  } else if (branchId) {
    where.push("s.branch_id=$" + (params.push(branchId)));
  }
  try {
    const result = await pool.query(`
      SELECT s.id, s.branch_id AS "branchId", b.name AS "branchName",
        s.title, s.is_combined AS "isCombined", s.starts_at AS "startsAt",
        s.expires_at AS "expiresAt", s.is_active AS "isActive",
        COUNT(r.id)::int AS "attendanceCount"
      FROM attendance_sessions s JOIN branches b ON b.id=s.branch_id
      LEFT JOIN attendance_records r ON r.session_id=s.id
      ${where.length ? "WHERE " + where.join(" AND ") : ""}
      GROUP BY s.id, b.name ORDER BY s.starts_at DESC
    `, params);
    return res.json({ sessions: result.rows });
  } catch (error) {
    console.error("attendance_sessions_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Daftar sesi absensi belum dapat dimuat.");
  }
});

app.post("/attendance/sessions", authenticate, allowRoles("CENTRAL", "BRANCH", "COACH"), async (req, res) => {
  const { branchId: requestedBranchId, title, combined, durationMinutes } = req.body || {};
  const branchId = req.user.role === "CENTRAL" ? requestedBranchId : req.user.branchId;
  const duration = durationMinutes ?? 180;
  if (!validUuid(branchId) || !validText(title, 160) || typeof combined !== "boolean" ||
      !Number.isInteger(duration) || duration < 1 || duration > 480 ||
      (combined && req.user.role !== "CENTRAL")) {
    return fail(res, 400, "INVALID_ATTENDANCE_SESSION", "Data sesi absensi tidak valid atau tidak sesuai hak akses.");
  }
  const token = crypto.randomBytes(32).toString("base64url");
  const tokenHash = hashAttendanceToken(token);
  try {
    const result = await pool.query(`
      INSERT INTO attendance_sessions(branch_id, created_by, title, is_combined, qr_token_hash, expires_at)
      SELECT b.id, $2, $3, $4, $5, NOW() + ($6 * INTERVAL '1 minute')
      FROM branches b WHERE b.id=$1 AND b.is_active=TRUE
      RETURNING id, branch_id AS "branchId", title, is_combined AS "isCombined",
        starts_at AS "startsAt", expires_at AS "expiresAt"
    `, [branchId, req.user.sub, title.trim(), combined, tokenHash, duration]);
    if (!result.rowCount) return fail(res, 400, "INVALID_BRANCH", "Cabang tidak aktif atau tidak ditemukan.");
    const session = result.rows[0];
    await pool.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'ATTENDANCE_SESSION_CREATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ sessionId: session.id, branchId, combined })]
    );
    return res.status(201).json({
      session,
      qrPayload: `BMWATT|${session.id}|${token}`
    });
  } catch (error) {
    console.error("attendance_session_create_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Sesi absensi belum dapat dibuat.");
  }
});

app.post("/attendance/check-in", authenticate, allowRoles("ATHLETE"), async (req, res) => {
  const payload = req.body?.qrPayload;
  if (typeof payload !== "string" || payload.length > 180 || !payload.startsWith("BMWATT|")) {
    return fail(res, 400, "INVALID_QR", "QR absensi tidak valid.");
  }
  const parts = payload.split("|");
  if (parts.length !== 3 || !validUuid(parts[1]) || !/^[A-Za-z0-9_-]{40,50}$/.test(parts[2])) {
    return fail(res, 400, "INVALID_QR", "QR absensi tidak valid.");
  }
  const tokenHash = hashAttendanceToken(parts[2]);
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const session = await client.query(`
      SELECT id, branch_id, is_combined FROM attendance_sessions
      WHERE id=$1 AND qr_token_hash=$2 AND is_active=TRUE
        AND NOW() BETWEEN starts_at AND expires_at
      FOR UPDATE
    `, [parts[1], tokenHash]);
    const member = await client.query(
      "SELECT id, branch_id FROM members WHERE user_id=$1 AND is_active=TRUE",
      [req.user.sub]
    );
    if (!session.rowCount || !member.rowCount ||
        (!session.rows[0].is_combined && String(session.rows[0].branch_id) !== String(member.rows[0].branch_id))) {
      await client.query("ROLLBACK");
      return fail(res, 403, "CHECK_IN_NOT_ALLOWED", "QR tidak aktif, kedaluwarsa, atau bukan untuk cabang anggota.");
    }
    const inserted = await client.query(`
      INSERT INTO attendance_records(session_id, member_id)
      VALUES ($1, $2) ON CONFLICT (session_id, member_id) DO NOTHING
      RETURNING id, checked_in_at AS "checkedInAt"
    `, [session.rows[0].id, member.rows[0].id]);
    if (!inserted.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 409, "ALREADY_CHECKED_IN", "Kehadiran untuk sesi ini sudah tercatat.");
    }
    await client.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'ATTENDANCE_CHECKED_IN', $2::jsonb)",
      [req.user.sub, JSON.stringify({ sessionId: session.rows[0].id, memberId: member.rows[0].id })]
    );
    await client.query("COMMIT");
    return res.status(201).json({ attendance: inserted.rows[0] });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("attendance_checkin_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Absensi belum dapat dicatat.");
  } finally {
    client.release();
  }
});

app.get("/attendance/me", authenticate, allowRoles("ATHLETE"), async (req, res) => {
  try {
    const result = await pool.query(`
      SELECT r.id, r.checked_in_at AS "checkedInAt", s.id AS "sessionId",
        s.title, s.starts_at AS "startsAt", b.name AS "branchName",
        s.is_combined AS "isCombined"
      FROM attendance_records r
      JOIN members m ON m.id=r.member_id
      JOIN attendance_sessions s ON s.id=r.session_id
      JOIN branches b ON b.id=s.branch_id
      WHERE m.user_id=$1 ORDER BY r.checked_in_at DESC
    `, [req.user.sub]);
    return res.json({ attendance: result.rows });
  } catch (error) {
    console.error("attendance_history_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Riwayat absensi belum dapat dimuat.");
  }
});

function financeBranchScope(req, requestedBranchId) {
  return resolveFinanceBranchScope(req.user.role, req.user.branchId, requestedBranchId);
}

app.get("/finance/cash", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { year, month, type } = req.query;
  if ((year !== undefined && !/^\\d{4}$/.test(year)) ||
      (month !== undefined && (!/^\\d{1,2}$/.test(month) || Number(month) < 1 || Number(month) > 12)) ||
      (type !== undefined && !["INCOME", "EXPENSE"].includes(type))) {
    return fail(res, 400, "INVALID_FILTER", "Filter laporan kas tidak valid.");
  }
  const branchId = financeBranchScope(req, req.query.branchId);
  if (req.user.role === "CENTRAL" && req.query.branchId && !validUuid(req.query.branchId)) {
    return fail(res, 400, "INVALID_BRANCH", "ID cabang tidak valid.");
  }
  const params = [];
  const where = [];
  if (branchId) where.push("c.branch_id=$" + (params.push(branchId)));
  if (year) where.push("EXTRACT(YEAR FROM c.occurred_on)=$" + (params.push(Number(year))));
  if (month) where.push("EXTRACT(MONTH FROM c.occurred_on)=$" + (params.push(Number(month))));
  if (type) where.push("c.entry_type=$" + (params.push(type)));
  try {
    const result = await pool.query(`
      SELECT c.id, c.branch_id AS "branchId", b.name AS "branchName",
        c.entry_type AS type, c.description, c.source, c.amount,
        c.occurred_on AS "occurredOn", c.created_at AS "createdAt"
      FROM cash_transactions c JOIN branches b ON b.id=c.branch_id
      ${where.length ? "WHERE " + where.join(" AND ") : ""}
      ORDER BY c.occurred_on DESC, c.created_at DESC
    `, params);
    const totals = result.rows.reduce((a, row) => {
      const amount = Number(row.amount);
      if (row.type === "INCOME") a.income += amount;
      else a.expense += amount;
      return a;
    }, { income: 0, expense: 0 });
    return res.json({ entries: result.rows, totals: { ...totals, balance: totals.income - totals.expense } });
  } catch (error) {
    console.error("cash_list_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Laporan kas belum dapat dimuat.");
  }
});

app.post("/finance/cash", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { branchId: requestedBranchId, type, description, source, amount, occurredOn } = req.body || {};
  const branchId = financeBranchScope(req, requestedBranchId);
  if (!branchId || !validUuid(branchId) || !["INCOME", "EXPENSE"].includes(type) ||
      !validText(description, 180) || !Number.isSafeInteger(amount) || amount <= 0 ||
      (source != null && (typeof source !== "string" || source.length > 120)) ||
      (occurredOn != null && !validDateOnly(occurredOn))) {
    return fail(res, 400, "INVALID_CASH_ENTRY", "Data transaksi kas tidak valid atau cabang belum dipilih.");
  }
  try {
    const result = await pool.query(`
      INSERT INTO cash_transactions(branch_id, recorded_by, entry_type, description, source, amount, occurred_on)
      SELECT b.id, $2, $3, $4, $5, $6, COALESCE($7::date, CURRENT_DATE)
      FROM branches b WHERE b.id=$1 AND b.is_active=TRUE
      RETURNING id, branch_id AS "branchId", entry_type AS type, description, source, amount,
        occurred_on AS "occurredOn", created_at AS "createdAt"
    `, [branchId, req.user.sub, type, description.trim(), source?.trim() || null, amount, occurredOn || null]);
    if (!result.rowCount) return fail(res, 400, "INVALID_BRANCH", "Cabang tidak aktif atau tidak ditemukan.");
    await pool.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'CASH_ENTRY_CREATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ entryId: result.rows[0].id, branchId, type, amount })]
    );
    return res.status(201).json({ entry: result.rows[0] });
  } catch (error) {
    console.error("cash_create_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Transaksi kas belum dapat disimpan.");
  }
});

app.get("/finance/dues/settings", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const branchId = financeBranchScope(req, req.query.branchId);
  if (req.user.role === "CENTRAL" && req.query.branchId && !validUuid(req.query.branchId)) {
    return fail(res, 400, "INVALID_BRANCH", "ID cabang tidak valid.");
  }
  try {
    const result = await pool.query(`
      SELECT s.branch_id AS "branchId", b.name AS "branchName",
        s.monthly_amount AS "monthlyAmount", s.updated_at AS "updatedAt"
      FROM branch_dues_settings s JOIN branches b ON b.id=s.branch_id
      ${branchId ? "WHERE s.branch_id=$1" : ""}
      ORDER BY b.name
    `, branchId ? [branchId] : []);
    return res.json({ settings: result.rows });
  } catch (error) {
    console.error("dues_settings_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Pengaturan iuran belum dapat dimuat.");
  }
});

app.put("/finance/dues/settings", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { branchId: requestedBranchId, monthlyAmount } = req.body || {};
  const branchId = financeBranchScope(req, requestedBranchId);
  if (!branchId || !validUuid(branchId) || !Number.isSafeInteger(monthlyAmount) || monthlyAmount < 0) {
    return fail(res, 400, "INVALID_DUES_AMOUNT", "Cabang atau nominal iuran tidak valid.");
  }
  try {
    const result = await pool.query(`
      INSERT INTO branch_dues_settings(branch_id, monthly_amount, updated_by)
      SELECT id, $2, $3 FROM branches WHERE id=$1 AND is_active=TRUE
      ON CONFLICT (branch_id) DO UPDATE
      SET monthly_amount=EXCLUDED.monthly_amount, updated_by=EXCLUDED.updated_by, updated_at=NOW()
      RETURNING branch_id AS "branchId", monthly_amount AS "monthlyAmount", updated_at AS "updatedAt"
    `, [branchId, monthlyAmount, req.user.sub]);
    if (!result.rowCount) return fail(res, 400, "INVALID_BRANCH", "Cabang tidak aktif atau tidak ditemukan.");
    await pool.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'DUES_RATE_UPDATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ branchId, monthlyAmount })]
    );
    return res.json({ setting: result.rows[0] });
  } catch (error) {
    console.error("dues_settings_update_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Nominal iuran belum dapat diperbarui.");
  }
});

app.get("/finance/dues", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { year, month, status } = req.query;
  if (!/^\\d{4}$/.test(String(year || "")) ||
      !/^\\d{1,2}$/.test(String(month || "")) || Number(month) < 1 || Number(month) > 12 ||
      (status !== undefined && !["UNPAID", "PARTIAL", "PAID"].includes(status))) {
    return fail(res, 400, "INVALID_FILTER", "Periode atau status iuran tidak valid.");
  }
  const branchId = financeBranchScope(req, req.query.branchId);
  if (req.user.role === "CENTRAL" && req.query.branchId && !validUuid(req.query.branchId)) {
    return fail(res, 400, "INVALID_BRANCH", "ID cabang tidak valid.");
  }
  const params = [Number(year), Number(month)];
  let where = "WHERE d.period_year=$1 AND d.period_month=$2";
  if (branchId) { params.push(branchId); where += " AND d.branch_id=$3"; }
  if (status) {
    const idx = params.push(status);
    where += status === "PAID" ? " AND d.amount_paid=d.amount_due" :
      status === "PARTIAL" ? " AND d.amount_paid>0 AND d.amount_paid<d.amount_due" :
      " AND d.amount_paid=0";
  }
  try {
    const result = await pool.query(`
      SELECT d.id, d.member_id AS "memberId", m.full_name AS "memberName",
        d.branch_id AS "branchId", b.name AS "branchName", d.period_year AS year,
        d.period_month AS month, d.amount_due AS "amountDue", d.amount_paid AS "amountPaid",
        CASE WHEN d.amount_paid=d.amount_due THEN 'PAID'
          WHEN d.amount_paid>0 THEN 'PARTIAL' ELSE 'UNPAID' END AS status,
        d.payment_method AS "paymentMethod", d.paid_at AS "paidAt",
        d.adjustment_reason AS "adjustmentReason"
      FROM member_dues d JOIN members m ON m.id=d.member_id JOIN branches b ON b.id=d.branch_id
      ${where} ORDER BY m.full_name
    `, params);
    return res.json({ dues: result.rows });
  } catch (error) {
    console.error("dues_list_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Rekap iuran belum dapat dimuat.");
  }
});

app.post("/finance/dues/charges", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { memberId, year, month, amount, adjustmentReason } = req.body || {};
  if (!validUuid(memberId) || !Number.isInteger(year) || year < 2000 || year > 2200 ||
      !Number.isInteger(month) || month < 1 || month > 12 ||
      (amount != null && (!Number.isSafeInteger(amount) || amount < 0)) ||
      (adjustmentReason != null && (typeof adjustmentReason !== "string" || adjustmentReason.length > 300))) {
    return fail(res, 400, "INVALID_DUES_CHARGE", "Data tagihan iuran tidak valid.");
  }
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const member = await client.query("SELECT id, branch_id FROM members WHERE id=$1 AND is_active=TRUE FOR SHARE", [memberId]);
    if (!member.rowCount || (req.user.role === "BRANCH" && String(member.rows[0].branch_id) !== String(req.user.branchId))) {
      await client.query("ROLLBACK");
      return fail(res, 404, "MEMBER_NOT_FOUND", "Anggota tidak ditemukan pada cabang yang dapat diakses.");
    }
    const branchId = member.rows[0].branch_id;
    const rate = await client.query("SELECT monthly_amount FROM branch_dues_settings WHERE branch_id=$1", [branchId]);
    const standardAmount = Number(rate.rows[0]?.monthly_amount ?? 0);
    const amountDue = amount ?? standardAmount;
    if (!isDuesAdjustmentValid(standardAmount, amount, adjustmentReason)) {
      await client.query("ROLLBACK");
      return fail(res, 400, "ADJUSTMENT_REASON_REQUIRED", "Alasan penyesuaian iuran wajib diisi.");
    }
    const created = await client.query(`
      INSERT INTO member_dues(member_id, branch_id, period_year, period_month, amount_due, adjustment_reason, adjusted_by, created_by)
      VALUES ($1,$2,$3,$4,$5,$6,$7,$7)
      ON CONFLICT (member_id, period_year, period_month) DO NOTHING
      RETURNING id, member_id AS "memberId", branch_id AS "branchId",
        period_year AS year, period_month AS month, amount_due AS "amountDue", amount_paid AS "amountPaid"
    `, [memberId, branchId, year, month, amountDue, amount !== undefined && amount !== standardAmount ? adjustmentReason.trim() : null, req.user.sub]);
    if (!created.rowCount) {
      await client.query("ROLLBACK");
      return fail(res, 409, "DUES_ALREADY_EXISTS", "Tagihan anggota untuk bulan tersebut sudah dibuat.");
    }
    await client.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'DUES_CHARGE_CREATED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ duesId: created.rows[0].id, memberId, branchId, year, month, amountDue })]
    );
    await client.query("COMMIT");
    return res.status(201).json({ due: created.rows[0] });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("dues_charge_create_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Tagihan iuran belum dapat dibuat.");
  } finally {
    client.release();
  }
});

app.post("/finance/dues/:id/payment", authenticate, allowRoles("CENTRAL", "BRANCH"), async (req, res) => {
  const { amount, method } = req.body || {};
  if (!validUuid(req.params.id) || !Number.isSafeInteger(amount) || amount <= 0 ||
      !["CASH", "TRANSFER", "EWALLET"].includes(method)) {
    return fail(res, 400, "INVALID_PAYMENT", "Nominal atau metode pembayaran tidak valid.");
  }
  const client = await pool.connect();
  try {
    await client.query("BEGIN");
    const found = await client.query("SELECT * FROM member_dues WHERE id=$1 FOR UPDATE", [req.params.id]);
    const due = found.rows[0];
    if (!due || (req.user.role === "BRANCH" && String(due.branch_id) !== String(req.user.branchId))) {
      await client.query("ROLLBACK");
      return fail(res, 404, "DUES_NOT_FOUND", "Tagihan tidak ditemukan pada cabang yang dapat diakses.");
    }
    if (!canRecordPayment(due.amount_due, due.amount_paid, amount)) {
      await client.query("ROLLBACK");
      return fail(res, 409, "OVERPAYMENT", "Pembayaran melebihi sisa tagihan.");
    }
    const updated = await client.query(`
      UPDATE member_dues SET amount_paid=amount_paid+$2, payment_method=$3,
        paid_at=CASE WHEN amount_paid+$2=amount_due THEN NOW() ELSE paid_at END
      WHERE id=$1
      RETURNING id, amount_due AS "amountDue", amount_paid AS "amountPaid",
        payment_method AS "paymentMethod", paid_at AS "paidAt"
    `, [req.params.id, amount, method]);
    await client.query(
      "INSERT INTO registration_audit(actor_id, action, details) VALUES ($1, 'DUES_PAYMENT_RECORDED', $2::jsonb)",
      [req.user.sub, JSON.stringify({ duesId: req.params.id, amount, method })]
    );
    await client.query("COMMIT");
    return res.json({ due: updated.rows[0] });
  } catch (error) {
    await client.query("ROLLBACK");
    console.error("dues_payment_failed", error.message);
    return fail(res, 500, "INTERNAL_ERROR", "Pembayaran iuran belum dapat dicatat.");
  } finally {
    client.release();
  }
});

app.use((error, _req, res, _next) => {
  console.error("unhandled_api_error", error.message);
  fail(res, 500, "INTERNAL_ERROR", "Terjadi kesalahan pada server.");
});

const server = app.listen(PORT, () => console.log(`BMW Team API listening on :${PORT}`));
async function shutdown() {
  server.close(async () => {
    await pool.end();
    process.exit(0);
  });
}
process.on("SIGTERM", shutdown);
process.on("SIGINT", shutdown);
