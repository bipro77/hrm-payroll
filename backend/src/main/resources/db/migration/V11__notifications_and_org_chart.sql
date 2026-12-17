-- In-app notifications: kept in the database so they are there when the user comes back, and
-- pushed live to anyone who has the site open.
CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       VARCHAR(30)  NOT NULL,
    title      VARCHAR(120) NOT NULL,
    body       VARCHAR(255) NOT NULL,
    link       VARCHAR(120),
    read_at    TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notifications_unread ON notifications (user_id) WHERE read_at IS NULL;

-- Who an employee reports to. Empty for the person at the top. If the manager's record is
-- deleted, the people under them simply have no manager until HR sets a new one.
ALTER TABLE employees
    ADD COLUMN manager_id BIGINT REFERENCES employees (id) ON DELETE SET NULL;
CREATE INDEX idx_employee_manager ON employees (manager_id);
