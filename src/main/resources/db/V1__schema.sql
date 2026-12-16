-- Zeiten sind Millisekunden seit 1970 in UTC; tz ist die Zeitzone beim Erfassen (z.B. Europe/Berlin).
-- Die Dauer wird nie gespeichert, sondern immer aus start_ms und end_ms berechnet.

CREATE TABLE activity (
    id       INTEGER PRIMARY KEY,
    start_ms INTEGER NOT NULL,
    end_ms   INTEGER NOT NULL,
    tz       TEXT    NOT NULL,
    app      TEXT    NOT NULL,
    exe      TEXT    NOT NULL,
    title    TEXT    NOT NULL,
    domain   TEXT,
    url      TEXT,
    CHECK (end_ms >= start_ms)
);
CREATE INDEX activity_start ON activity (start_ms);

CREATE TABLE presence (
    id       INTEGER PRIMARY KEY,
    start_ms INTEGER NOT NULL,
    end_ms   INTEGER NOT NULL,
    tz       TEXT    NOT NULL,
    state    TEXT    NOT NULL CHECK (state IN ('active', 'idle')),
    CHECK (end_ms >= start_ms)
);
CREATE INDEX presence_start ON presence (start_ms);

CREATE TABLE timer (
    id       INTEGER PRIMARY KEY,
    name     TEXT    NOT NULL UNIQUE,
    color    TEXT    NOT NULL,
    archived INTEGER NOT NULL DEFAULT 0
);

-- end_ms ist leer, solange der Timer laeuft.
CREATE TABLE time_block (
    id       INTEGER PRIMARY KEY,
    timer_id INTEGER NOT NULL REFERENCES timer (id),
    start_ms INTEGER NOT NULL,
    end_ms   INTEGER,
    tz       TEXT    NOT NULL,
    source   TEXT    NOT NULL CHECK (source IN ('live', 'manual', 'edited')),
    note     TEXT,
    CHECK (end_ms IS NULL OR end_ms >= start_ms)
);
CREATE INDEX time_block_start ON time_block (start_ms);

CREATE TABLE category (
    id    INTEGER PRIMARY KEY,
    name  TEXT NOT NULL UNIQUE,
    color TEXT NOT NULL
);

CREATE TABLE rule (
    id          INTEGER PRIMARY KEY,
    category_id INTEGER NOT NULL REFERENCES category (id),
    field       TEXT    NOT NULL CHECK (field IN ('app', 'domain', 'title')),
    pattern     TEXT    NOT NULL,
    priority    INTEGER NOT NULL DEFAULT 0
);
