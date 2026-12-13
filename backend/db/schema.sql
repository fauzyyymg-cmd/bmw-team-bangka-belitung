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
