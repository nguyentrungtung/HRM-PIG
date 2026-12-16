-- TASK-042 (US-28): enable PostgreSQL unaccent extension for accent-insensitive Vietnamese directory search.
create extension if not exists unaccent;
