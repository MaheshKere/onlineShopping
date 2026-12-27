CREATE TABLE public.products (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sku varchar(64) NOT NULL UNIQUE CHECK (sku = btrim(sku) AND sku <> ''),
    name varchar(200) NOT NULL CHECK (btrim(name) <> ''),
    price numeric NOT NULL CHECK (
        price BETWEEN 0 AND 9999999999.99 AND price = round(price, 2)
    ),
    currency varchar(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$')
);

GRANT SELECT, INSERT, UPDATE ON public.products TO catalog_app;
