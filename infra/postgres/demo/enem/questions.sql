BEGIN;
SELECT pg_advisory_xact_lock(hashtext('aja-enem-2017-2021-questions-v1'));
CREATE TABLE IF NOT EXISTS questions.demo_seed_state(seed_key text PRIMARY KEY, seeded_at timestamptz NOT NULL DEFAULT now());
SELECT EXISTS (SELECT FROM questions.demo_seed_state WHERE seed_key = 'enem-2017-2021-v2') AS loaded \gset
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
    IF (SELECT count(*) FROM enem_questions) <> 120 OR (SELECT count(image_file_id) FROM enem_questions) <> 26
        OR EXISTS (SELECT FROM enem_questions GROUP BY year, area, difficulty HAVING count(*) <> 2)
    THEN RAISE EXCEPTION 'Lote de questoes ENEM incompleto'; END IF;
END $$;
INSERT INTO questions.question_bank
    (id, revision, created_at, subject, topic, difficulty, institution, year, statement, options,
     correct_option, explanation, image_file_id, image_alt)
SELECT id, 1, now(), subject, topic, difficulty, 'Inep (Enem)', year, statement,
       ARRAY(SELECT jsonb_array_elements_text(options)), correct_option, explanation, image_file_id, image_alt
FROM enem_questions
ON CONFLICT (id) DO NOTHING;
DO $$ BEGIN
    IF EXISTS (
        SELECT FROM enem_questions s JOIN questions.question_bank q USING (id)
        WHERE (q.year, q.institution, q.subject, q.topic, q.difficulty, q.statement, q.options, q.correct_option,
               q.explanation, q.image_file_id, q.image_alt, q.withdrawn_at)
            IS DISTINCT FROM (s.year, 'Inep (Enem)'::text, s.subject, s.topic, s.difficulty, s.statement,
               ARRAY(SELECT jsonb_array_elements_text(s.options)), s.correct_option, s.explanation,
               s.image_file_id, s.image_alt, NULL::timestamptz)
    ) THEN RAISE EXCEPTION 'Questao ENEM existente difere do lote'; END IF;
END $$;
-- Retira apenas os itens substituídos da primeira seleção e preserva seus registros.
UPDATE questions.question_bank SET withdrawn_at = now()
WHERE institution = 'Inep (Enem)' AND withdrawn_at IS NULL AND id IN (
    'enem-2017-31360', 'enem-2017-44273', 'enem-2017-45300',
    'enem-2017-48663', 'enem-2018-112051', 'enem-2018-30331',
    'enem-2018-84853', 'enem-2018-88496', 'enem-2019-118161',
    'enem-2019-14273', 'enem-2019-39708', 'enem-2019-97169',
    'enem-2020-111819', 'enem-2020-112012', 'enem-2020-49826',
    'enem-2020-84063', 'enem-2020-95948', 'enem-2021-117832',
    'enem-2021-118231', 'enem-2021-85525', 'enem-2021-97577'
);
INSERT INTO questions.demo_seed_state (seed_key) VALUES ('enem-2017-2021-v2');
\endif
-- Retira os três exemplos anteriores ao Enem também nos volumes já atualizados.
UPDATE questions.question_bank SET withdrawn_at = now()
WHERE id IN ('demo-question-1','demo-question-2','demo-question-3')
  AND institution = 'Acervo demonstrativo AJA' AND withdrawn_at IS NULL;
COMMIT;
