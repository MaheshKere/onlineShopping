CREATE TABLE public.categories (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(100) NOT NULL UNIQUE CHECK (btrim(name) <> '')
);

ALTER TABLE public.products
    ADD COLUMN category_id bigint REFERENCES public.categories(id);

GRANT SELECT, INSERT ON public.categories TO catalog_app;
