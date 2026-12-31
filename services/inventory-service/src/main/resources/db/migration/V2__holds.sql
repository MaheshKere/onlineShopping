ALTER TABLE stock ADD COLUMN version bigint NOT NULL DEFAULT 0;
CREATE TABLE holds (
    id uuid PRIMARY KEY,
    sku varchar(64) NOT NULL REFERENCES stock,
    quantity integer NOT NULL CHECK (quantity > 0),
    expires_at timestamptz NOT NULL
);
CREATE INDEX holds_expiry ON holds(expires_at);
GRANT UPDATE (available, version) ON stock TO inventory_app;
GRANT SELECT, INSERT, DELETE ON holds TO inventory_app;
GRANT UPDATE (expires_at) ON holds TO inventory_app;
