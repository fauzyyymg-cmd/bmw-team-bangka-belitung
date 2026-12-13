CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE IF NOT EXISTS branches (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  code TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS users (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  username TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  display_name TEXT NOT NULL,
  role TEXT NOT NULL CHECK (role IN ('CENTRAL', 'BRANCH', 'COACH', 'ATHLETE')),
  branch_id UUID REFERENCES branches(id),
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CHECK (role = 'CENTRAL' OR branch_id IS NOT NULL)
);

CREATE TABLE IF NOT EXISTS registration_settings (
  singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
  is_open BOOLEAN NOT NULL DEFAULT FALSE,
  public_url TEXT,
  updated_by UUID REFERENCES users(id),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
INSERT INTO registration_settings(singleton) VALUES (TRUE) ON CONFLICT (singleton) DO NOTHING;

CREATE TABLE IF NOT EXISTS registration_allowed_branches (
  branch_id UUID PRIMARY KEY REFERENCES branches(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS athlete_applications (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  full_name TEXT NOT NULL,
  birth_date DATE NOT NULL,
  whatsapp TEXT NOT NULL,
  selected_branch_id UUID NOT NULL REFERENCES branches(id),
  status TEXT NOT NULL DEFAULT 'WAITING_BRANCH'
    CHECK (status IN ('WAITING_BRANCH', 'WAITING_CENTRAL', 'APPROVED', 'REJECTED')),
  branch_approved_by UUID REFERENCES users(id),
  branch_approved_at TIMESTAMPTZ,
  central_approved_by UUID REFERENCES users(id),
  central_approved_at TIMESTAMPTZ,
  rejected_by UUID REFERENCES users(id),
  rejection_level TEXT CHECK (rejection_level IN ('BRANCH', 'CENTRAL')),
  rejection_reason TEXT,
  activated_user_id UUID UNIQUE REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CHECK (
    status <> 'APPROVED' OR
    (branch_approved_by IS NOT NULL AND branch_approved_at IS NOT NULL
     AND central_approved_by IS NOT NULL AND central_approved_at IS NOT NULL)
  )
);

CREATE TABLE IF NOT EXISTS registration_audit (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  application_id UUID REFERENCES athlete_applications(id) ON DELETE CASCADE,
  actor_id UUID REFERENCES users(id),
  action TEXT NOT NULL,
  details JSONB NOT NULL DEFAULT '{}'::jsonb,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS athlete_applications_status_idx ON athlete_applications(status);
CREATE INDEX IF NOT EXISTS athlete_applications_branch_idx ON athlete_applications(selected_branch_id);


-- One-time activation credentials are stored only as SHA-256 hashes.
CREATE TABLE IF NOT EXISTS athlete_activation_tokens (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  application_id UUID NOT NULL UNIQUE REFERENCES athlete_applications(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL UNIQUE,
  expires_at TIMESTAMPTZ NOT NULL,
  used_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS athlete_activation_tokens_expiry_idx
  ON athlete_activation_tokens(expires_at) WHERE used_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS users_username_ci_idx ON users (lower(username));

-- Enforce the rule: one active Admin Cabang account per branch.
CREATE UNIQUE INDEX IF NOT EXISTS one_branch_admin_per_branch_idx
  ON users(branch_id) WHERE role = 'BRANCH';


-- Member profiles are separate from login accounts; a member may exist without app access.
CREATE TABLE IF NOT EXISTS members (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID UNIQUE REFERENCES users(id) ON DELETE SET NULL,
  full_name TEXT NOT NULL,
  birth_date DATE NOT NULL,
  whatsapp TEXT NOT NULL,
  branch_id UUID NOT NULL REFERENCES branches(id),
  category TEXT NOT NULL CHECK (category IN ('ATHLETE', 'COACH', 'STAFF')),
  gender TEXT CHECK (gender IN ('MALE', 'FEMALE')),
  joined_year INTEGER CHECK (joined_year IS NULL OR joined_year BETWEEN 1950 AND 2200),
  competition_category TEXT,
  photo_url TEXT,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS members_branch_category_idx ON members(branch_id, category, is_active);
CREATE INDEX IF NOT EXISTS members_name_idx ON members(full_name);


-- Branch-owned cash ledger. Central administrators may view/manage any branch;
-- branch administrators are always scoped to their own branch by API policy.
CREATE TABLE IF NOT EXISTS cash_transactions (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  branch_id UUID NOT NULL REFERENCES branches(id),
  recorded_by UUID NOT NULL REFERENCES users(id),
  entry_type TEXT NOT NULL CHECK (entry_type IN ('INCOME', 'EXPENSE')),
  description TEXT NOT NULL,
  source TEXT,
  amount BIGINT NOT NULL CHECK (amount > 0),
  occurred_on DATE NOT NULL DEFAULT CURRENT_DATE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS cash_transactions_branch_date_idx
  ON cash_transactions(branch_id, occurred_on DESC);

-- Monthly dues belong to branches; there is no central dues account.
CREATE TABLE IF NOT EXISTS branch_dues_settings (
  branch_id UUID PRIMARY KEY REFERENCES branches(id) ON DELETE CASCADE,
  monthly_amount BIGINT NOT NULL CHECK (monthly_amount >= 0),
  updated_by UUID NOT NULL REFERENCES users(id),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS member_dues (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  member_id UUID NOT NULL REFERENCES members(id),
  branch_id UUID NOT NULL REFERENCES branches(id),
  period_year INTEGER NOT NULL CHECK (period_year BETWEEN 2000 AND 2200),
  period_month INTEGER NOT NULL CHECK (period_month BETWEEN 1 AND 12),
  amount_due BIGINT NOT NULL CHECK (amount_due >= 0),
  amount_paid BIGINT NOT NULL DEFAULT 0 CHECK (amount_paid >= 0),
  payment_method TEXT CHECK (payment_method IN ('CASH', 'TRANSFER', 'EWALLET')),
  paid_at TIMESTAMPTZ,
  adjustment_reason TEXT,
  adjusted_by UUID REFERENCES users(id),
  created_by UUID NOT NULL REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE(member_id, period_year, period_month),
  CHECK (amount_paid <= amount_due)
);
CREATE INDEX IF NOT EXISTS member_dues_branch_period_idx
  ON member_dues(branch_id, period_year, period_month);


-- Attendance QR tokens are random and only their SHA-256 hashes are stored.
CREATE TABLE IF NOT EXISTS attendance_sessions (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  branch_id UUID NOT NULL REFERENCES branches(id),
  created_by UUID NOT NULL REFERENCES users(id),
  title TEXT NOT NULL,
  is_combined BOOLEAN NOT NULL DEFAULT FALSE,
  qr_token_hash TEXT NOT NULL UNIQUE,
  starts_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  expires_at TIMESTAMPTZ NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CHECK (expires_at > starts_at)
);
CREATE INDEX IF NOT EXISTS attendance_sessions_branch_start_idx
  ON attendance_sessions(branch_id, starts_at DESC);
CREATE TABLE IF NOT EXISTS attendance_records (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  session_id UUID NOT NULL REFERENCES attendance_sessions(id) ON DELETE CASCADE,
  member_id UUID NOT NULL REFERENCES members(id),
  checked_in_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE(session_id, member_id)
);
CREATE INDEX IF NOT EXISTS attendance_records_member_time_idx
  ON attendance_records(member_id, checked_in_at DESC);
