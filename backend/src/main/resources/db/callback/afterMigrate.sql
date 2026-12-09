-- Runs after every migrate as the owner (TASK-013 Q2): lets hrm_app log in with APP_DB_PASSWORD.
-- Plain statement on purpose: Flyway does not replace placeholders inside dollar-quoted bodies.
-- APP_DB_PASSWORD must not contain a single quote. Empty = PostgreSQL clears the password, so the
-- application cannot connect and the missing setting shows at once.
alter role hrm_app login password '${app_db_password}';
