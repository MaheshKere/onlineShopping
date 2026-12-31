-- Run only through Compare-CatalogPlans.ps1 on its private V1 + V2 database.
DO $$
BEGIN
    IF current_database() <> 'catalog_plan_lab' THEN
        RAISE EXCEPTION 'Expected disposable catalog_plan_lab';
    END IF;
END $$;
SET statement_timeout = '30s';
SET max_parallel_workers_per_gather = 0;
SHOW server_version;
INSERT INTO categories(name)
SELECT 'Category ' || n FROM generate_series(1, 100) n;
INSERT INTO products(sku, name, price, currency, category_id)
SELECT 'LAB-' || n, 'Product ' || n, (n * 7919) % 10000, 'INR',
       CASE WHEN n % 10 <> 0 THEN 1 + (n / 10) % 100 END
FROM generate_series(1, 100000) n;
VACUUM ANALYZE categories;
VACUUM ANALYZE products;

CREATE TEMP TABLE cases (label text PRIMARY KEY, sql_text text);
INSERT INTO cases VALUES
('first page', 'SELECT p.id, c.id AS category_id, c.name AS category, p.currency, p.name, p.price, p.sku
 FROM products p LEFT JOIN categories c ON c.id=p.category_id
 ORDER BY p.price DESC, p.id DESC OFFSET 0 LIMIT 10'),
('all count', 'SELECT count(p.id) FROM products p'),
('range count', 'SELECT count(p.id) FROM products p WHERE p.price BETWEEN 9000 AND 9099');
INSERT INTO cases SELECT 'deep page', replace(sql_text, 'OFFSET 0', 'OFFSET 90000')
FROM cases WHERE label = 'first page';

CREATE TEMP TABLE observations (
    phase text, label text, run int, elapsed_ms numeric, hits int, reads int, plan jsonb
);
CREATE TEMP TABLE answers (phase text, label text, result jsonb);
CREATE FUNCTION pg_temp.measure(stage text) RETURNS void LANGUAGE plpgsql AS $$
DECLARE
    test record;
    report jsonb;
    answer jsonb;
BEGIN
    FOR test IN SELECT * FROM cases ORDER BY label LOOP
        -- Materialize the result once for warmup and ordered result comparison.
        EXECUTE 'SELECT jsonb_agg(row_to_json(t)) FROM (' || test.sql_text || ') t' INTO answer;
        INSERT INTO answers VALUES (stage, test.label, answer);
        FOR i IN 1..5 LOOP
            EXECUTE 'EXPLAIN (ANALYZE, BUFFERS, TIMING OFF, FORMAT JSON) ' || test.sql_text INTO report;
            INSERT INTO observations VALUES (stage, test.label, i,
                (report->0->>'Execution Time')::numeric,
                (report->0->'Plan'->>'Shared Hit Blocks')::int,
                (report->0->'Plan'->>'Shared Read Blocks')::int, report->0->'Plan');
        END LOOP;
    END LOOP;
END $$;

SELECT pg_temp.measure('before');
CREATE INDEX lab_products_price_id ON products (price, id);
SELECT pg_size_pretty(pg_relation_size('lab_products_price_id')) AS index_size;
SELECT pg_temp.measure('after');

DO $$
BEGIN
    IF EXISTS (SELECT label FROM answers GROUP BY label
               HAVING count(*) <> 2 OR count(DISTINCT result) <> 1)
       OR EXISTS (SELECT FROM answers WHERE label LIKE '%page' AND jsonb_array_length(result) <> 10)
       OR EXISTS (SELECT FROM answers WHERE label = 'range count' AND result->0->>'count' <> '1000') THEN
        RAISE EXCEPTION 'Unexpected query results or changed ordering';
    END IF;
END $$;

SELECT label, phase, percentile_disc(0.5) WITHIN GROUP (ORDER BY elapsed_ms) AS median_ms,
       percentile_disc(0.5) WITHIN GROUP (ORDER BY hits) AS median_hits,
       percentile_disc(0.5) WITHIN GROUP (ORDER BY reads) AS median_reads
FROM observations GROUP BY label, phase ORDER BY label, phase DESC;

-- Report one representative plan per case. Actual rows are per loop.
WITH RECURSIVE nodes AS (
    SELECT label, phase, plan, 0 AS depth FROM observations WHERE run = 3
    UNION ALL
    SELECT label, phase, child, depth + 1 FROM nodes
    CROSS JOIN LATERAL jsonb_array_elements(plan->'Plans') child
)
SELECT label, phase, repeat('  ', depth) || concat_ws(' ', plan->>'Node Type',
       plan->>'Scan Direction', plan->>'Index Name', plan->>'Relation Name', plan->>'Sort Method') AS operation,
       plan->>'Plan Rows' AS estimated, plan->>'Actual Rows' AS actual, plan->>'Actual Loops' AS loops
FROM nodes ORDER BY label, phase DESC, depth;
