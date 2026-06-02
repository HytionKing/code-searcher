CREATE TABLE IF NOT EXISTS repo (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    name            TEXT    NOT NULL UNIQUE,
    git_url         TEXT    NOT NULL,
    gitlab_host     TEXT,
    project_path    TEXT,
    auth_type       TEXT    NOT NULL DEFAULT 'TOKEN',
    access_token    TEXT,
    username        TEXT,
    password        TEXT,
    branch_prefix   TEXT,
    swagger_paths   TEXT,
    actuator_path   TEXT,
    jvm_args        TEXT,
    spring_profile  TEXT,
    created_at      TEXT    NOT NULL,
    updated_at      TEXT    NOT NULL
);

CREATE TABLE IF NOT EXISTS task (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    repo_id         INTEGER NOT NULL,
    repo_name       TEXT    NOT NULL,
    branches        TEXT    NOT NULL,
    modules         TEXT,
    status          TEXT    NOT NULL DEFAULT 'PENDING',
    summary         TEXT,
    created_by      TEXT,
    created_at      TEXT    NOT NULL,
    started_at      TEXT,
    finished_at     TEXT
);

CREATE TABLE IF NOT EXISTS task_module (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id         INTEGER NOT NULL,
    branch          TEXT    NOT NULL,
    module_name     TEXT    NOT NULL,
    module_path     TEXT,
    status          TEXT    NOT NULL DEFAULT 'PENDING',
    port            INTEGER,
    pid             INTEGER,
    pgid            INTEGER,
    jar_path        TEXT,
    log_file        TEXT,
    error_message   TEXT,
    started_at      TEXT,
    finished_at     TEXT,
    keep_alive_until TEXT
);

CREATE INDEX IF NOT EXISTS idx_task_module_task ON task_module(task_id);
CREATE INDEX IF NOT EXISTS idx_task_created ON task(created_at);
