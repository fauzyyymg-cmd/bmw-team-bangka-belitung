# BMW TEAM BANGKA BELITUNG — Central API

This backend is a first server-side foundation for the native Android app. It is separate from the existing website files.

## Stack
- Node.js 20+
- Express
- PostgreSQL
- bcrypt password verification
- Short-lived HS256 access tokens (8 hours)

## Local setup
1. Create a PostgreSQL database.
2. For a new database, run the schema: `psql "$DATABASE_URL" -f db/schema.sql`. For an existing database created from the earlier schema, apply migrations in order: `psql "$DATABASE_URL" -f db/migrations/002_athlete_activation_tokens.sql` then `psql "$DATABASE_URL" -f db/migrations/003_one_branch_admin_per_branch.sql` and `psql "$DATABASE_URL" -f db/migrations/004_member_directory.sql`, then `psql "$DATABASE_URL" -f db/migrations/005_cash_and_dues.sql`, then `psql "$DATABASE_URL" -f db/migrations/006_attendance.sql`.
3. Copy `.env.example` to `.env`; set a strong random `JWT_SECRET` (at least 32 characters), database URL and allowed CORS origin.
4. Run `npm install`, then `npm start`.

Create the initial Central Admin using the one-time provisioning command. Set `INITIAL_ADMIN_USERNAME`, `INITIAL_ADMIN_NAME`, and `INITIAL_ADMIN_PASSWORD` (minimum 12 characters) in the deployment environment, then run `npm run create-central-admin`. The command stores only a bcrypt hash. Do not commit real credentials or production secrets.

## Current endpoints
- `GET /health` — API/database health.
- `GET /members` — Central sees all branches; Branch Admin and Coach see their own branch; Athlete sees only their linked profile. Optional filters: `branchId`, `category`, `active` (Central only can select a branch).
- `POST /members` — Central/Branch creates an athlete, coach, or staff profile; Branch Admin branch scope comes from the authenticated token.
- `PATCH /members/:id` — Central/Branch memperbarui biodata; Admin Cabang tetap dibatasi cabangnya.
- `GET /members/me` — Atlet/Pelatih mengambil profil yang terhubung dengan akun login.
- `PATCH /members/:id/status` — Central changes any member status; Branch Admin only within own branch.
- `GET /finance/cash` and `POST /finance/cash` — laporan serta pencatatan pemasukan/pengeluaran per cabang.
- `GET /finance/dues/settings` and `PUT /finance/dues/settings` — nominal iuran bulanan masing-masing cabang; tidak ada kas iuran pusat.
- `GET /finance/dues`, `POST /finance/dues/charges`, and `POST /finance/dues/:id/payment` — tagihan bulanan, penyesuaian nominal per anggota dengan alasan, dan pembayaran tunai/transfer/e-wallet.
- `GET /attendance/sessions` / `POST /attendance/sessions` — buat dan lihat sesi QR; hanya Admin Pusat dapat membuat sesi gabungan.
- `POST /attendance/check-in` / `GET /attendance/me` — Atlet mencatat kehadiran lewat QR dan melihat riwayat pribadi.
- `GET /branches` — Central Admin sees all branches; Branch Admin sees only its own branch.
- `POST /branches` — Central Admin creates a branch.
- `PATCH /branches/:id` — Central Admin updates a branch name or active status; deactivated branches are removed from the registration allowlist and their users cannot log in.
- `POST /branches/:id/admin` — Central Admin creates the branch's single Admin Cabang account; password is stored as a bcrypt hash.
- `POST /auth/login` — verifies an active account and issues an 8-hour token.
- `GET /registration/settings` — public registration availability and active allowed branches.
- `PUT /registration/settings` — Central Admin only; open/close and branch allowlist.
- `POST /registration/applications` — public submission; validates open state, selected branch and branch allowlist.
- `GET /registration/applications` — authenticated Central Admin sees all; Branch Admin is restricted to their own branch.
- `POST /registration/applications/:id/approve` — Branch Admin performs first approval; Central Admin performs final approval.
- `POST /registration/applications/:id/reject` — authorized reviewer rejects with mandatory reason.
- `POST /registration/activate` — exchanges a one-time activation token for an Athlete account; requires a new username and password (minimum 12 characters).

## Important limitations
- This API is not deployed and is not yet connected to the Android client.
- The initial Central Admin account must be provisioned securely. Branches and Branch Admin accounts can only be created by an authenticated Central Admin. The database enforces at most one Branch Admin account per branch.
- After Central Admin final approval, the API creates a random one-time activation token (48-hour expiry); only its SHA-256 hash is stored. The raw token is returned once in the final-approval response for controlled manual delivery. Do not post it publicly or put it in logs. The applicant creates their username and password through `POST /registration/activate`; the Athlete account is created only in that transaction. WhatsApp/SMS delivery is not integrated yet. That activation and notification flow must be implemented before operational use.
- Cash, dues, attendance, member photo upload/storage, QR check-in, push notifications, password reset, refresh/revocation and audit administration are not yet implemented here.
- Use HTTPS, managed PostgreSQL backups, secret management, monitoring, and a production security review before real member data is stored.
