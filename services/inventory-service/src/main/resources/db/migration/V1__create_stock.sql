CREATE TABLE stock (
    sku varchar(64) PRIMARY KEY CHECK (sku = btrim(sku) AND sku <> '' AND sku ~ '[^[:space:]]'),
    available integer NOT NULL CHECK (available >= 0)
);

GRANT SELECT ON stock TO inventory_app;
