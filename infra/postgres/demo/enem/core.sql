BEGIN;
SELECT pg_advisory_xact_lock(hashtext('aja-enem-2017-2021-core-v1'));
SELECT EXISTS (SELECT FROM core.demo_seed_state WHERE seed_key = 'enem-2017-2021-v2') AS loaded \gset
\if :loaded
\echo 'ENEM: imagens ja carregadas.'
\else
CREATE TEMP TABLE enem_figures (
    id text PRIMARY KEY, question_id text UNIQUE NOT NULL, size integer NOT NULL,
    sha256 text NOT NULL, content text NOT NULL,
    CHECK (size > 0 AND size = octet_length(decode(content, 'base64'))),
    CHECK (sha256 = encode(sha256(decode(content, 'base64')), 'hex'))
) ON COMMIT DROP;
\copy enem_figures FROM '/opt/aja/demo/enem/imagens.csv' WITH (FORMAT csv, HEADER MATCH)
DO $$ BEGIN
    IF (SELECT count(*) FROM enem_figures) <> 26 THEN RAISE EXCEPTION 'Lote de imagens ENEM incompleto'; END IF;
END $$;
INSERT INTO core.files (id, owner_id, purpose, parent_id, name, mime, size, sha256, status, expires_at, content, created_at)
SELECT id, NULL, 'question', question_id, id || '.png', 'image/png', size, sha256, 'attached', NULL,
       decode(content, 'base64'), now() FROM enem_figures
ON CONFLICT (id) DO NOTHING;
DO $$ BEGIN
    IF EXISTS (
        SELECT FROM enem_figures s JOIN core.files f USING (id)
        WHERE (f.parent_id, f.purpose, f.mime, f.status, f.sha256, f.content)
            IS DISTINCT FROM (s.question_id, 'question'::text, 'image/png'::text, 'attached'::text, s.sha256, decode(s.content, 'base64'))
    ) THEN RAISE EXCEPTION 'Imagem ENEM existente difere do lote'; END IF;
END $$;
INSERT INTO core.demo_seed_state (seed_key) VALUES ('enem-2017-2021-v2');
\endif
COMMIT;
