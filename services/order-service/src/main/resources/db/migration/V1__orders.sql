CREATE TABLE orders (
    id uuid PRIMARY KEY,
    buyer uuid NOT NULL,
    request_key uuid NOT NULL,
    fingerprint text NOT NULL,
    sku varchar(64) NOT NULL,
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 100),
    price numeric(12,2) NOT NULL CHECK (price >= 0),
    currency varchar(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    state text NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','CONFIRMED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (buyer, request_key)
);
GRANT SELECT, INSERT, UPDATE(state) ON orders TO order_app;
