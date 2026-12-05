-- Preserve existing database records while neutralizing the singleton display name.
UPDATE application_metadata
SET application_name = 'Hospital Management System'
WHERE id = 1;
