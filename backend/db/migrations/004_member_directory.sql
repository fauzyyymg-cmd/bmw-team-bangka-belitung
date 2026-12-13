-- Member directory and profile data for central/branch management.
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
