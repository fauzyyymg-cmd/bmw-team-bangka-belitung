-- Enforce at most one active Branch Admin account per branch.
CREATE UNIQUE INDEX IF NOT EXISTS one_branch_admin_per_branch_idx
  ON users(branch_id) WHERE role = 'BRANCH' AND is_active = TRUE;
