-- Catalyst routes users to a single dashboard based on their account role.
-- Resolve any multiple assignments explicitly before applying this constraint.
ALTER TABLE user_roles ADD CONSTRAINT uq_user_roles_user UNIQUE (user_id);
