ALTER TABLE security_audit_events ADD COLUMN actor_user_id UUID REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE security_audit_events ADD COLUMN target_user_id UUID REFERENCES users(id) ON DELETE SET NULL;

UPDATE security_audit_events SET actor_user_id = user_id WHERE actor_user_id IS NULL;

CREATE INDEX ix_security_audit_events_actor_created ON security_audit_events (actor_user_id, created_at DESC);
CREATE INDEX ix_security_audit_events_filter_created ON security_audit_events (event_type, outcome, created_at DESC, id DESC);
