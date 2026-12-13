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
2. Run the schema: `psql "$DATABASE_URL" -f db/schema.sql`.
3. Copy `.env.example` to `.env`; set a strong random `JWT_SECRET` (at least 32 characters), database URL and allowed CORS origin.
4. Run `npm install`, then `npm start`.

Create the initial Central Admin using the one-time provisioning command. Set `INITIAL_ADMIN_USERNAME`, `INITIAL_ADMIN_NAME`, and `INITIAL_ADMIN_PASSWORD` (minimum 12 characters) in the deployment environment, then run `npm run create-central-admin`. The command stores only a bcrypt hash. Do not commit real credentials or production secrets.

## Current endpoints
- `GET /health` — API/database health.
- `POST /auth/login` — verifies an active account and issues an 8-hour token.
- `GET /registration/settings` — public registration availability and active allowed branches.
- `PUT /registration/settings` — Central Admin only; open/close and branch allowlist.
- `POST /registration/applications` — public submission; validates open state, selected branch and branch allowlist.
- `GET /registration/applications` — authenticated Central Admin sees all; Branch Admin is restricted to their own branch.
- `POST /registration/applications/:id/approve` — Branch Admin performs first approval; Central Admin performs final approval.
- `POST /registration/applications/:id/reject` — authorized reviewer rejects with mandatory reason.

## Important limitations
- This API is not deployed and is not yet connected to the Android client.
- The initial Central Admin account must be provisioned securely; no public account-creation endpoint exists.
- Final approval records eligibility (`APPROVED`) but does not yet create/login-enable an athlete account or issue an activation credential. That activation and notification flow must be implemented before operational use.
- Cash, dues, attendance, member profile, photo storage, QR check-in, push notifications, password reset, refresh/revocation and audit administration are not yet implemented here.
- Use HTTPS, managed PostgreSQL backups, secret management, monitoring, and a production security review before real member data is stored.
