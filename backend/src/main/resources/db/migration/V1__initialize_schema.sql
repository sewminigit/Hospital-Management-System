-- Phase 01 foundation migration. Business tables are introduced in later phases.
CREATE TABLE application_metadata (
    id SMALLINT PRIMARY KEY,
    application_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_application_metadata_singleton CHECK (id = 1)
);
INSERT INTO application_metadata (id, application_name)
VALUES (1, 'SLT Hospital Management System');
