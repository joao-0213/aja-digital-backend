\getenv groups_base64 DEMO_GROUPS_BASE64
BEGIN;
SET LOCAL TIME ZONE 'America/Sao_Paulo';
SELECT pg_advisory_xact_lock(hashtext('aja-demo-seed-core'));
SELECT EXISTS (SELECT FROM core.demo_seed_state WHERE seed_key = 'cursinho-araucaria-v1') AS loaded \gset
\if :loaded
\echo 'Cursinho Araucária já carregado.'
\else

-- Somente os rótulos originais da demonstração podem ser atualizados.
UPDATE core.classes c SET name = v.name, code = v.code, normalized_code = v.code,
    revision = revision + 1, updated_at = now(), updated_by = 'demo-admin'
FROM (VALUES
    ('demo-class', 'Horizonte - turma interdisciplinar', 'Turma Pinha', 'PINHA-N'),
    ('demo-class-2', 'Ateliê de Ciências', 'Turma Sapé', 'SAPE-T'),
    ('demo-class-old', 'Turma arquivo 2024', 'Turma Grimpa', 'GRIMPA-M')
) AS v(id, old_name, name, code)
WHERE c.id = v.id AND c.revision = 1 AND c.name = v.old_name;

UPDATE core.subjects s SET name = v.name, revision = revision + 1, updated_at = now(), updated_by = 'demo-admin'
FROM (VALUES
    ('demo-subject', 'Matemática e Proporções', 'Matemática'),
    ('demo-subject-2', 'Ciências em Contexto', 'Biologia'),
    ('demo-subject-old', 'Matemática - acervo histórico', 'Matemática')
) AS v(id, old_name, name) WHERE s.id = v.id AND s.revision = 1 AND s.name = v.old_name;
UPDATE core.materials SET title = 'Escalas cartográficas no Enem', content = 'Compare a distância medida no mapa com o percurso real.',
    video_url = 'https://www.youtube.com/watch?v=le36vtIZW-w', revision = revision + 1, updated_at = now()
WHERE id = 'demo-material-3' AND revision = 1 AND video_url = 'https://www.youtube.com/watch?v=aqz-KE-bpKQ';
UPDATE core.announcements SET title = 'Plantão de proporcionalidade', body = 'Traga uma questão em que você precisou converter unidades antes de aplicar a regra de três.',
    revision = revision + 1, updated_at = now()
WHERE id = 'demo-announcement-1' AND revision = 1 AND title = 'Feira de ideias nesta sexta';
UPDATE core.topics t SET updated_at = greatest(t.created_at, coalesce(r.last_reply, t.created_at)),
    last_activity_at = greatest(t.created_at, coalesce(r.last_reply, t.created_at))
FROM (SELECT id, (SELECT max(created_at) FROM core.topic_replies WHERE topic_id = topics.id) AS last_reply
      FROM core.topics WHERE id IN ('demo-topic','demo-topic-2')) r
WHERE t.id = r.id AND t.revision = 1 AND t.updated_at < t.created_at;

-- Os links fictícios da feira passam a abrir o cálculo entregue pelo próprio aluno.
WITH portfolio(submission_id, old_url, filename, budget) AS (VALUES
    ('demo-submission-pending-feedback','https://example.org/aja-demo-alex','orcamento-alex.csv',
     E'Produto,Quantidade,Preco unitario (R$),Subtotal (R$)\nBanana (kg),3,6,18\nLaranja (kg),2,5,10\nTotal,,,28\n'),
    ('demo-submission','https://example.org/aja-demo','orcamento-bia.csv',
     E'Produto,Quantidade,Preco unitario (R$),Subtotal (R$)\nCenoura (kg),4,5,20\nBatata (kg),6,4,24\nTotal,,,44\n')
), files AS (
    INSERT INTO core.files (id, owner_id, purpose, parent_id, name, mime, size, sha256, status, content, created_at)
    SELECT s.id || '-csv', s.user_id, 'work', s.assessment_id, p.filename, 'text/csv', octet_length(p.budget),
           encode(sha256(convert_to(p.budget,'UTF8')),'hex'), 'attached', convert_to(p.budget,'UTF8'), s.created_at
    FROM portfolio p JOIN core.submissions s ON s.id = p.submission_id
    WHERE s.revision = 1 AND jsonb_array_length(s.attachments) = 1 AND s.attachments->0->>'url' = p.old_url
    RETURNING id, name
)
UPDATE core.submissions s SET attachments = jsonb_build_array(jsonb_build_object('kind','file','fileId',f.id,'name',f.name)),
    revision = revision + 1, updated_at = now()
FROM files f WHERE f.id = s.id || '-csv';

INSERT INTO core.users (id, revision, created_at, updated_at, updated_by, name, email, normalized_email, password_hash, role, active, email_confirmed_at)
SELECT 'demo-' || alias, 1, now() - interval '30 days', now() - interval '29 days', 'demo-admin', name,
       alias || '@aja.local.test', alias || '@aja.local.test',
       CASE WHEN role = 'teacher' THEN :'teacher_hash' ELSE :'student_hash' END, role, true, now() - interval '29 days'
FROM (VALUES
    ('rafael', 'Rafael Nunes', 'teacher'), ('helena', 'Helena Prado', 'teacher'), ('mauro', 'Mauro Lima', 'teacher'),
    ('clara', 'Clara Luz', 'teacher'), ('lia', 'Lia Martins', 'student'), ('tomas', 'Tomás Reis', 'student'),
    ('iara', 'Iara Lopes', 'student')
) AS u(alias, name, role);

INSERT INTO core.classes (id, revision, created_at, updated_at, updated_by, name, code, normalized_code, year, shift, active)
VALUES ('demo-pinhao', 1, now() - interval '28 days', now() - interval '28 days', 'demo-admin',
        'Turma Pinhão', 'PINHAO-M', 'PINHAO-M', extract(year from current_date)::int, 'Manhã', true);
INSERT INTO core.enrollments (id, revision, created_at, updated_at, updated_by, class_id, email, normalized_email,
                              student_id, status, created_by, enrolled_at, ended_at)
SELECT 'demo-matricula-' || alias, 1, now() - interval '27 days', now() - CASE WHEN status = 'active' THEN interval '26 days' ELSE interval '12 days' END,
       'demo-admin', 'demo-pinhao', alias || '@aja.local.test', alias || '@aja.local.test',
       CASE WHEN status <> 'cancelled' THEN 'demo-' || alias END, status, 'demo-admin',
       CASE WHEN status <> 'cancelled' THEN now() - interval '26 days' END,
       CASE WHEN status = 'ended' THEN now() - interval '12 days' END
FROM (VALUES ('lia','active'), ('tomas','active'), ('iara','ended'), ('lista-espera','cancelled')) AS e(alias,status);

CREATE TEMP TABLE curriculum (slug text PRIMARY KEY, subject text, color text, icon text, area text, module text, lesson text, content text) ON COMMIT DROP;
\copy curriculum FROM '/opt/aja/demo/curriculo.csv' WITH (FORMAT csv, HEADER MATCH)
CREATE TEMP TABLE course ON COMMIT DROP AS
SELECT c.*, cohort.class_id, cohort.prefix || slug AS subject_id,
       CASE area WHEN 'exatas' THEN 'demo-teacher' WHEN 'natureza' THEN 'demo-rafael'
                 WHEN 'humanas' THEN 'demo-mauro' WHEN 'linguagens' THEN 'demo-helena' END AS teacher_id
FROM curriculum c CROSS JOIN (VALUES ('demo-class','demo-pinha-'), ('demo-pinhao','demo-pinhao-')) cohort(class_id,prefix)
WHERE cohort.class_id <> 'demo-class' OR slug NOT IN ('matematica','biologia');

INSERT INTO core.subjects (id, revision, created_at, updated_at, updated_by, class_id, name, color, icon, description)
SELECT subject_id, 1, now()-interval '25 days', now()-interval '25 days', 'demo-admin', class_id, subject, color, icon, module FROM course;
INSERT INTO core.subjects (id, revision, created_at, updated_at, updated_by, class_id, name, color, icon, description)
VALUES ('demo-sape-portugues', 1, now(), now(), 'demo-admin', 'demo-class-2', 'Língua Portuguesa', 'violet', 'languages', 'Acolhimento e diagnóstico de leitura da nova turma.');
INSERT INTO core.subject_teachers (subject_id, teacher_id) SELECT subject_id, teacher_id FROM course;
INSERT INTO core.subject_teachers (subject_id, teacher_id) VALUES ('demo-sape-portugues','demo-helena'), ('demo-pinhao-matematica','demo-rafael');
INSERT INTO core.modules (id, revision, created_at, updated_at, updated_by, subject_id, title, description, order_index)
SELECT subject_id || '-mod', 1, now()-interval '24 days', now()-interval '24 days', teacher_id, subject_id, module, lesson, 0 FROM course;
INSERT INTO core.materials (id, revision, created_at, updated_at, updated_by, author_id, module_id, title, kind, duration, content, order_index)
SELECT subject_id || '-aula', 1, now()-interval '23 days', now()-interval '23 days', teacher_id, teacher_id,
       subject_id || '-mod', lesson, 'lesson', 12, content, 0 FROM course;

INSERT INTO core.assessments (id, module_id, kind, status, revision, published_at, deadline, allow_late, created_at, updated_at, updated_by, title, description, max_grade, required, order_index)
SELECT id, subject_id || '-mod', kind, status, 1, CASE WHEN status = 'published' THEN now()-interval '8 days' END,
       current_date + due_days + time '23:59', late, now()-interval '9 days', now()-interval '8 days',
       teacher_id, title, instructions, 10, required, position
FROM (VALUES
    ('demo-redacao-pinha','demo-pinha-redacao','work','published',7,false,true,0,'Redação da semana','Defenda uma tese sobre o acesso à cultura no Brasil. Envie o texto com dois argumentos e uma proposta de intervenção.'),
    ('demo-redacao-pinhao','demo-pinhao-redacao','work','published',-1,true,true,0,'Oficina de reescrita','Revise a tese sobre o acesso à cultura. Entregue a segunda versão e destaque uma mudança na argumentação.'),
    ('demo-fichamento','demo-pinhao-historia','work','draft',NULL,false,false,0,'Laboratório de fontes históricas','Planeje um fichamento sobre os critérios de cidadania na Primeira República.'),
    ('demo-portfolio','demo-pinhao-matematica','work','published',4,false,true,0,'Portfólio de escalas','Selecione um material de referência em PDF e explique na próxima aula como converter a escala de um mapa.'),
    ('demo-cinematica','demo-pinhao-fisica','quiz','published',5,false,true,0,'Simulado de cinemática','Resolva as questões de velocidade média e confira as unidades antes de enviar.'),
    ('demo-cinematica-livre','demo-pinhao-fisica','quiz','published',NULL,false,false,1,'Treino livre de cinemática','Retome as conversões de unidade e consulte a resolução após a entrega.'),
    ('demo-cinematica-encerrado','demo-pinhao-fisica','quiz','published',-2,false,true,2,'Diagnóstico de cinemática','Resolva os problemas de deslocamento para identificar o que revisar.')
) a(id, subject_id, kind, status, due_days, late, required, position, title, instructions) JOIN course USING (subject_id);

INSERT INTO core.assessment_questions (assessment_id, question_id, position, source, snapshot)
SELECT a.id, q.id, q.position, 'author',
       jsonb_build_object('id', q.id, 'origin', 'author', 'subject', 'Física', 'topic', 'Cinemática',
          'difficulty', 'easy', 'institution', 'Cursinho Araucária', 'year', extract(year from current_date)::int,
          'image', NULL, 'statement', q.statement, 'options', q.options, 'correct', q.correct, 'explanation', q.explanation)
FROM core.assessments a CROSS JOIN (VALUES
    ('demo-velocidade',0,'Um ônibus percorre 18 km em 30 min. Qual é sua velocidade média?',ARRAY['9 km/h','18 km/h','36 km/h','60 km/h'],2,'Divida 18 km por 0,5 h.'),
    ('demo-deslocamento',1,'Uma ciclista mantém 5 m/s por dois minutos. Qual distância percorre?',ARRAY['10 m','60 m','150 m','600 m'],3,'Dois minutos são 120 segundos. Multiplique 5 por 120.')
) q(id,position,statement,options,correct,explanation)
WHERE a.id IN ('demo-cinematica','demo-cinematica-livre','demo-cinematica-encerrado');

INSERT INTO core.attempts (id, assessment_id, user_id, revision, created_at, updated_at, updated_by, started_at, answers, question_order, questions)
SELECT 'demo-tentativa-lia', assessment_id, 'demo-lia', 1, now()-interval '1 hour', now()-interval '1 hour', 'demo-lia',
       now()-interval '1 hour', '{"demo-velocidade":2}', jsonb_agg(question_id ORDER BY position), jsonb_agg(snapshot ORDER BY position)
FROM core.assessment_questions WHERE assessment_id='demo-cinematica' GROUP BY assessment_id;

INSERT INTO core.files (id, owner_id, purpose, parent_id, name, mime, size, sha256, status, content, created_at)
SELECT 'demo-portfolio-pdf', 'demo-tomas', 'work', 'demo-portfolio', name, mime, size, sha256, 'attached', content, now()-interval '3 days'
FROM core.files WHERE id='demo-file-pdf';
INSERT INTO core.files (id, owner_id, purpose, parent_id, name, mime, size, sha256, status, content, created_at)
SELECT 'demo-texto-tomas','demo-tomas','work','demo-redacao-pinhao','reescrita.txt','text/plain',octet_length(content),
       encode(sha256(content),'hex'),'attached',content,now()
FROM (SELECT convert_to(E'Acesso à cultura\n\nPara quem depende de dois ônibus, uma visita gratuita à biblioteca ainda tem um custo. Uma política de leitura precisa considerar tanto o acervo quanto a possibilidade de chegar até ele.\n\nLevar parte do acervo aos terminais de ônibus aproxima o empréstimo de livros do caminho que as pessoas já percorrem. A prefeitura pode avaliar a iniciativa pela quantidade de leitores que voltam a retirar livros.\n\nNa reescrita, substituí a expressão “falta de interesse” pela descrição de uma barreira concreta: o preço da passagem.','UTF8') AS content) essay;
INSERT INTO core.submissions (id, revision, created_at, updated_at, updated_by, assessment_id, user_id, attachments, submitted_at, receipt_id, feedback_draft)
VALUES ('demo-rascunho-lia',1,now()-interval '2 days',now()-interval '2 days','demo-lia','demo-redacao-pinhao','demo-lia','[]',NULL,NULL,NULL),
       ('demo-reescrita-tomas',2,now(),now(),'demo-tomas','demo-redacao-pinhao','demo-tomas',
        '[{"kind":"file","fileId":"demo-texto-tomas","name":"reescrita.txt"},{"kind":"link","name":"Biblioteca Pública do Paraná","url":"https://www.bpp.pr.gov.br/"}]',
        now(),'demo-recibo-reescrita',NULL),
       ('demo-entrega-tomas',3,now()-interval '3 days',now()-interval '1 day','demo-teacher','demo-portfolio','demo-tomas',
        '[{"kind":"file","fileId":"demo-portfolio-pdf","name":"proporcoes.pdf"}]',now()-interval '2 days','demo-recibo-tomas',
        jsonb_build_object('comment','O guia apresenta a razão corretamente. Mostre também a conversão de centímetros para quilômetros.',
                            'grade',8,'author',jsonb_build_object('id','demo-teacher','name',(SELECT name FROM core.users WHERE id='demo-teacher')),'createdAt',now()-interval '1 day'));

INSERT INTO core.material_progress (id, revision, created_at, updated_at, updated_by, user_id, material_id, completed, last_access)
SELECT 'demo-leitura-' || slug, 1, now()-interval '3 days', now()-interval '1 day', 'demo-lia', 'demo-lia',
       subject_id || '-aula', slug='historia', now()-interval '1 day' FROM course WHERE class_id='demo-pinhao' AND slug IN ('fisica','historia');

INSERT INTO core.announcements (id, revision, created_at, updated_at, updated_by, created_by, class_id, subject_id, title, body, notify, occurrence)
VALUES ('demo-simulado-geral',1,now()-interval '2 days',now()-interval '2 days','demo-admin','demo-admin','demo-pinhao',NULL,
        'Simulado de primeira fase','Traga caneta preta, água e documento. A correção comentada acontece na aula seguinte.',false,jsonb_build_object('date',current_date+6,'allDay',true)),
       ('demo-plantao',1,now()-interval '1 day',now()-interval '1 day','demo-helena','demo-helena','demo-pinhao','demo-pinhao-redacao',
        'Plantão de reescrita','Traga a introdução da sua redação para uma leitura em dupla.',false,jsonb_build_object('date',current_date+2,'time','10:30','allDay',false)),
       ('demo-aviso-leitura',1,now(),now(),'demo-mauro','demo-mauro','demo-class','demo-pinha-historia',
        'Leitura para o próximo encontro','Sublinhe no texto uma regra eleitoral de 1891 e anote quem ela excluía.',false,NULL);

INSERT INTO core.files (id, owner_id, purpose, parent_id, name, mime, size, sha256, status, content, created_at)
SELECT 'demo-figura-forum','demo-lia','forum','demo-pinhao-matematica','grupos.png','image/png',
       octet_length(content),encode(sha256(content),'hex'),'attached',content,now()-interval '3 days'
FROM (SELECT decode(:'groups_base64','base64') AS content) groups_image;
INSERT INTO core.topics (id, revision, created_at, updated_at, last_activity_at, updated_by, author_id, class_id, subject_id, title, body, tags, target_type, target_id, attachment_id)
VALUES ('demo-duvida-razao',2,now()-interval '3 days',now()-interval '1 day',now()-interval '1 day','demo-lia','demo-lia','demo-pinhao','demo-pinhao-matematica',
        'Quando duas razões são equivalentes?','No desenho há dois grupos iguais. Se dobrarmos os dois grupos, a razão entre eles muda?','["razão","revisão"]',
        'material','demo-pinhao-matematica-aula','demo-figura-forum'),
       ('demo-duvida-modernismo',1,now()-interval '1 day',now()-interval '1 day',now()-interval '1 day','demo-tomas','demo-tomas','demo-pinhao','demo-pinhao-literatura',
        'Como reconhecer a ironia no poema?','Na questão do Enem 2017, que contraste ajuda a interpretar a cena de O farrista?','["modernismo","Enem"]','question','enem-2017-84380',NULL);
INSERT INTO core.topic_replies (id, topic_id, revision, created_at, updated_at, updated_by, author_id, body)
VALUES ('demo-resposta-razao','demo-duvida-razao',1,now()-interval '2 days',now()-interval '2 days','demo-rafael','demo-rafael',
        'A razão se mantém. Por exemplo, 2 dividido por 2 e 4 dividido por 4 dão 1. O fator usado no numerador também aparece no denominador.');
UPDATE core.topics SET solution_reply_id='demo-resposta-razao' WHERE id='demo-duvida-razao';
INSERT INTO core.topic_votes VALUES ('demo-resposta-razao','demo-lia',now()-interval '1 day');
INSERT INTO core.topic_reads VALUES ('demo-duvida-razao','demo-lia',now()), ('demo-duvida-modernismo','demo-tomas',now());

INSERT INTO core.attendance (id, revision, created_at, updated_at, updated_by, subject_id, class_date, class_time, records)
VALUES ('demo-chamada-historia',1,now()-interval '15 days',now()-interval '15 days','demo-mauro','demo-pinhao-historia',current_date-15,'09:00',
        '{"demo-lia":true,"demo-tomas":false,"demo-iara":true}'),
       ('demo-chamada-fisica',1,now()-interval '4 days',now()-interval '4 days','demo-rafael','demo-pinhao-fisica',current_date-4,'10:00',
        '{"demo-lia":false,"demo-tomas":true}');

-- O resumo da disciplina lê esta projeção, inclusive para avisos gerais da turma.
INSERT INTO core.subject_publications (subject_id, publication_id)
SELECT m.subject_id, 'material:' || a.id FROM core.materials a JOIN core.modules m ON m.id=a.module_id
WHERE a.id LIKE 'demo-%' AND m.withdrawn_at IS NULL
UNION ALL
SELECT m.subject_id, 'assessment:' || a.id FROM core.assessments a JOIN core.modules m ON m.id=a.module_id
WHERE a.id LIKE 'demo-%' AND a.status='published' AND m.withdrawn_at IS NULL
UNION ALL
SELECT s.id, 'notice:' || a.id FROM core.announcements a JOIN core.subjects s ON s.class_id=a.class_id AND (a.subject_id IS NULL OR s.id=a.subject_id)
WHERE a.id LIKE 'demo-%' AND a.withdrawn_at IS NULL
ON CONFLICT DO NOTHING;
INSERT INTO core.subject_visits (subject_id,user_id,seen_at,publication_ids)
VALUES ('demo-pinhao-fisica','demo-lia',now()-interval '1 day','["material:demo-pinhao-fisica-aula"]');

INSERT INTO core.subject_visits (subject_id,user_id,seen_at)
SELECT 'demo-subject', u.id, now()-interval '1 hour'
FROM core.users u
WHERE u.id IN ('demo-admin','demo-teacher','demo-student','demo-student-2')
  AND NOT EXISTS (SELECT FROM core.subject_visits v WHERE v.user_id=u.id AND v.seen_at IS NOT NULL)
ON CONFLICT DO NOTHING;
INSERT INTO core.subject_visits (subject_id,user_id,seen_at)
VALUES ('demo-pinhao-matematica','demo-lia',now()-interval '1 hour'),
       ('demo-pinhao-matematica','demo-tomas',now()-interval '1 hour'),
       ('demo-pinhao-matematica','demo-rafael',now()-interval '1 hour');

INSERT INTO core.demo_seed_state (seed_key) VALUES ('cursinho-araucaria-v1');
\endif
COMMIT;
