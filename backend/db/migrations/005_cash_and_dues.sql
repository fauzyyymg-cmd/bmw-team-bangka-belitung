-- Branch cash ledger and monthly member dues.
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
CREATE INDEX IF NOT EXISTS cash_transactions_branch_date_idx ON cash_transactions(branch_id, occurred_on DESC);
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
CREATE INDEX IF NOT EXISTS member_dues_branch_period_idx ON member_dues(branch_id, period_year, period_month);
