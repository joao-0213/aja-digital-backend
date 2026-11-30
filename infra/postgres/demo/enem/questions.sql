BEGIN;
SELECT pg_advisory_xact_lock(hashtext('aja-enem-2017-2021-questions-v1'));
SELECT EXISTS (SELECT FROM questions.demo_seed_state WHERE seed_key = 'enem-2017-2021-v1') AS loaded \gset
\if :loaded
\echo 'ENEM: questoes ja carregadas.'
\else
CREATE TEMP TABLE enem_questions (
    id text PRIMARY KEY, year integer NOT NULL CHECK (year BETWEEN 2017 AND 2021),
    area text NOT NULL CHECK (area IN ('CH','CN','LC','MT')), booklet integer NOT NULL,
    position integer NOT NULL, page integer NOT NULL, b double precision NOT NULL,
    cut1 double precision NOT NULL, cut2 double precision NOT NULL,
    subject text NOT NULL, topic text NOT NULL, difficulty text NOT NULL, statement text NOT NULL,
    options jsonb NOT NULL CHECK (jsonb_array_length(options) = 5),
    correct_option integer NOT NULL CHECK (correct_option BETWEEN 0 AND 4),
    explanation text NOT NULL, image_file_id text, image_alt text,
    UNIQUE (year, booklet, position),
    CHECK (difficulty = CASE WHEN b <= cut1 THEN 'easy' WHEN b <= cut2 THEN 'medium' ELSE 'hard' END),
    CHECK (btrim(explanation) <> '' AND btrim(topic) <> '' AND btrim(statement) <> '')
) ON COMMIT DROP;
\copy enem_questions FROM '/opt/aja/demo/enem/questoes.csv' WITH (FORMAT csv, HEADER MATCH)
DO $$ BEGIN
    IF (SELECT count(*) FROM enem_questions) <> 120 OR (SELECT count(image_file_id) FROM enem_questions) <> 5
        OR EXISTS (SELECT FROM enem_questions GROUP BY year, area, difficulty HAVING count(*) <> 2)
    THEN RAISE EXCEPTION 'Lote de questoes ENEM incompleto'; END IF;
END $$;
INSERT INTO questions.question_bank
    (id, revision, created_at, subject, topic, difficulty, institution, year, statement, options,
     correct_option, explanation, image_file_id, image_alt)
SELECT id, 1, now(), subject, topic, difficulty, 'Inep (Enem)', year, statement,
       ARRAY(SELECT jsonb_array_elements_text(options)), correct_option, explanation, image_file_id, image_alt
FROM enem_questions;
INSERT INTO questions.demo_seed_state (seed_key) VALUES ('enem-2017-2021-v1');
\endif
COMMIT;
