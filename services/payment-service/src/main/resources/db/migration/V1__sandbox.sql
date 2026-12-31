CREATE TABLE attempts (
    order_id uuid PRIMARY KEY,
    amount numeric(12,2) NOT NULL CHECK (amount > 0),
    currency varchar(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    status text NOT NULL CHECK (status IN ('UNKNOWN','PAID','DECLINED'))
);
-- Local provider simulator. This ledger commits independently of attempt state.
CREATE TABLE sandbox_charges (
    order_id uuid PRIMARY KEY,
    amount numeric(12,2) NOT NULL,
    currency varchar(3) NOT NULL,
    result text NOT NULL CHECK (result IN ('PAID','DECLINED'))
);
CREATE TABLE callbacks (
    event_id uuid PRIMARY KEY,
    order_id uuid NOT NULL REFERENCES attempts
);
GRANT SELECT, INSERT ON attempts, sandbox_charges, callbacks TO payment_app;
GRANT UPDATE(status) ON attempts TO payment_app;
