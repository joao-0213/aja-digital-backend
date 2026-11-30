\getenv physics_base64 DEMO_PHYSICS_BASE64
\getenv writing_base64 DEMO_WRITING_BASE64
BEGIN;
SET LOCAL TIME ZONE 'America/Sao_Paulo';
SELECT pg_advisory_xact_lock(hashtext('aja-demo-seed-core'));
SELECT EXISTS (SELECT FROM core.demo_seed_state WHERE seed_key = 'cursinho-pinha-v1') AS loaded \gset
\if :loaded
\echo 'Cenários da Turma Pinha já carregados.'
\else

INSERT INTO core.modules (id,revision,created_at,updated_at,updated_by,subject_id,title,description,order_index)
VALUES ('demo-pinha-graficos',1,now()-interval '15 days',now()-interval '15 days','demo-teacher','demo-subject',
        'Leitura de gráficos no Enem','Compare grandezas, interprete eixos e confira as unidades antes de calcular.',2);

INSERT INTO core.materials (id,revision,created_at,updated_at,updated_by,author_id,module_id,title,kind,duration,content,order_index)
VALUES ('demo-pinha-graficos-aula',1,now()-interval '12 days',now()-interval '12 days','demo-teacher','demo-teacher','demo-pinha-graficos',
        'Três passos para ler um gráfico','lesson',9,'1. Leia o título e identifique as unidades nos eixos. 2. Compare dois pontos na mesma escala. 3. Divida a variação da grandeza pela do tempo quando o problema pedir uma taxa. Por exemplo, 18 km em 30 min correspondem a 36 km/h.',0),
       ('demo-pinha-graficos-exercicio',1,now()-interval '10 days',now()-interval '10 days','demo-teacher','demo-teacher','demo-pinha-graficos',
        'Desafio: quando a escala engana?','lesson',7,'Imagine duas barras indicando 95 e 100 pontos. Se o eixo começa em 90, a segunda barra parece ter o dobro da altura. Descreva a diferença real e explique por que é importante conferir a origem do eixo antes de comparar.',1),
       ('demo-pinha-redacao-revisao',1,now()-interval '9 days',now()-interval '9 days','demo-helena','demo-helena','demo-pinha-redacao-mod',
        'Checklist de reescrita','lesson',8,'Sublinhe a tese. Em cada parágrafo, procure uma afirmação e uma evidência. Termine com agente, ação, meio, finalidade e detalhamento da proposta. Peça a um colega que leia sua introdução em voz alta.',1),
       ('demo-pinha-fisica-revisao',1,now()-interval '8 days',now()-interval '8 days','demo-rafael','demo-rafael','demo-pinha-fisica-mod',
        'Da tabela ao gráfico de posição','lesson',10,'O ônibus sai do terminal no tempo zero. Aos 15 minutos está no quilômetro 9, e aos 30 minutos no quilômetro 18. Monte a tabela, marque os pontos e explique por que a inclinação da reta é constante.',1);

INSERT INTO core.assessments (id,module_id,kind,status,revision,published_at,deadline,allow_late,created_at,updated_at,updated_by,title,description,max_grade,required,order_index)
SELECT id,module_id,kind,'published',1,now()-interval '7 days',current_date+days+time '23:59:59',allow_late,
       now()-interval '8 days',now()-interval '7 days',teacher,title,instructions,grade,required,position
FROM (VALUES
  ('demo-pinha-simulado-enem','demo-pinha-graficos','quiz',6,false,'demo-teacher','Simulado Enem: gráficos e proporções','Retome de onde parou e confira as unidades antes de entregar.',10,true,0),
  ('demo-pinha-diagnostico-enem','demo-pinha-graficos','quiz',-2,false,'demo-teacher','Diagnóstico Enem: Matemática','Consulte seu desempenho e revise a questão que errou.',10,false,1),
  ('demo-pinha-relatorio-fisica','demo-pinha-fisica-mod','work',-6,true,'demo-rafael','Relatório: o trajeto do ônibus','Entregue os dados do percurso em CSV ou planilha e explique a velocidade média em um parágrafo.',10,true,0),
  ('demo-pinha-redacao-corrigida','demo-pinha-redacao-mod','work',-3,false,'demo-helena','Redação diagnóstica: acesso à cultura','Defenda uma tese e proponha uma intervenção para ampliar o acesso às bibliotecas.',1000,false,1)
) activity(id,module_id,kind,days,allow_late,teacher,title,instructions,grade,required,position);

CREATE TEMP TABLE seed_enem (
    id text PRIMARY KEY, year integer, area text, booklet integer, position integer, page integer,
    b text, cut1 text, cut2 text, subject text, topic text, difficulty text, statement text, options jsonb,
    correct_option integer, explanation text, image_file_id text, image_alt text
) ON COMMIT DROP;
\copy seed_enem FROM '/opt/aja/demo/enem/questoes.csv' WITH (FORMAT csv, HEADER MATCH)

CREATE TEMP TABLE seed_quizzes ON COMMIT DROP AS
SELECT a.id AS assessment_id, q.question_id, q.position AS ordinal, e.*
FROM (VALUES
   ('demo-pinha-simulado-enem', ARRAY['enem-2019-54448','enem-2017-29086','enem-2017-27493']),
   ('demo-pinha-diagnostico-enem',ARRAY['enem-2017-29086','enem-2020-85053','enem-2018-15292']),
   ('demo-quiz', ARRAY['enem-2017-29086','enem-2017-27493']),
   ('demo-quiz-next', ARRAY['enem-2018-15292','enem-2020-85053']),
   ('demo-draft', ARRAY['enem-2017-29086'])
) seed(assessment_id,question_ids)
JOIN core.assessments a ON a.id=seed.assessment_id
CROSS JOIN LATERAL unnest(seed.question_ids) WITH ORDINALITY q(question_id,position)
JOIN seed_enem e ON e.id=q.question_id
WHERE a.revision=1 AND NOT EXISTS(SELECT FROM core.assessment_questions aq WHERE aq.assessment_id=a.id);

DO $$ BEGIN
    IF (SELECT count(*) FROM seed_quizzes WHERE assessment_id IN ('demo-pinha-simulado-enem','demo-pinha-diagnostico-enem')) <> 6
    THEN RAISE EXCEPTION 'Seleção incompleta para as avaliações Enem da Pinha'; END IF;
END $$;

INSERT INTO core.files (id,purpose,parent_id,name,mime,size,sha256,status,content,created_at)
SELECT q.assessment_id || '-' || f.id,'assessment',q.assessment_id,f.name,f.mime,f.size,f.sha256,'attached',f.content,now()-interval '7 days'
FROM seed_quizzes q JOIN core.files f ON f.id=q.image_file_id;

INSERT INTO core.assessment_questions (assessment_id,question_id,position,source,source_revision,snapshot)
SELECT q.assessment_id,q.question_id,q.ordinal-1,'bank',1,
       jsonb_build_object('id',q.question_id,'origin','bank','subject',q.subject,'topic',q.topic,'difficulty',q.difficulty,
           'institution','Inep (Enem)','year',q.year,'statement',q.statement,'options',q.options,'correct',q.correct_option,
           'explanation',q.explanation,'image',CASE WHEN q.image_file_id IS NOT NULL THEN
               jsonb_build_object('src','/api/v1/files/' || q.assessment_id || '-' || q.image_file_id || '/content','alt',q.image_alt) END)
FROM seed_quizzes q;

INSERT INTO core.attempts (id,assessment_id,user_id,revision,created_at,updated_at,updated_by,started_at,submitted_at,answers,question_order,questions,receipt_id,score,max_score)
SELECT t.id,q.assessment_id,'demo-student',1,now()-t.age,now()-t.age,'demo-student',now()-t.age,
       CASE WHEN t.score IS NOT NULL THEN now()-t.age END,
       jsonb_object_agg(q.question_id,CASE WHEN t.score=6.67 AND q.position=2 THEN ((q.snapshot->>'correct')::int+1)%5
                                         ELSE (q.snapshot->>'correct')::int END) FILTER (WHERE t.score IS NOT NULL OR q.position=0),
       jsonb_agg(q.question_id ORDER BY q.position),jsonb_agg(q.snapshot ORDER BY q.position),
       CASE WHEN t.score IS NOT NULL THEN t.id || '-recibo' END,t.score,CASE WHEN t.score IS NOT NULL THEN 10 END
FROM (VALUES
   ('demo-pinha-tentativa-enem','demo-pinha-simulado-enem',interval '2 hours',NULL::numeric),
   ('demo-pinha-resultado-enem','demo-pinha-diagnostico-enem',interval '3 days',6.67),
   ('demo-attempt','demo-quiz',interval '1 day',10)
) t(id,assessment_id,age,score)
JOIN core.assessment_questions q ON q.assessment_id=t.assessment_id AND q.source='bank'
GROUP BY t.id,q.assessment_id,t.age,t.score
ON CONFLICT (assessment_id,user_id) DO NOTHING;

WITH assets(id,owner_id,purpose,parent_id,name,mime,content) AS (VALUES
  ('demo-pinha-jpg','demo-student','forum','demo-pinha-fisica','trajeto-onibus.jpg','image/jpeg', decode(:'physics_base64','base64')),
  ('demo-pinha-webp','demo-student-2','forum','demo-pinha-redacao','plano-redacao.webp','image/webp', decode(:'writing_base64','base64')),
  ('demo-pinha-csv','demo-student','work','demo-pinha-relatorio-fisica','trajeto-onibus.csv','text/csv',
       convert_to(E'tempo_min,distancia_km\n0,0\n15,9\n30,18\n','UTF8')),
  ('demo-pinha-texto','demo-student','work','demo-pinha-redacao-corrigida','redacao-alex.txt','text/plain',
       convert_to(E'Uma biblioteca no caminho de casa\n\nO acesso à leitura é desigual quando visitar a biblioteca exige duas passagens de ônibus. Mesmo um acervo gratuito fica distante de quem tem pouco dinheiro e pouco tempo.\n\nA prefeitura pode criar pontos de empréstimo nos terminais, com acervo rotativo e funcionários da biblioteca. A circulação de livros e o retorno de leitores ajudariam a avaliar a medida.','UTF8'))
)
INSERT INTO core.files (id,owner_id,purpose,parent_id,name,mime,size,sha256,status,content,created_at)
SELECT id,owner_id,purpose,parent_id,name,mime,octet_length(content),encode(sha256(content),'hex'),'attached',content,now()-interval '6 days'
FROM assets;

INSERT INTO core.submissions (id,revision,created_at,updated_at,updated_by,assessment_id,user_id,attachments,submitted_at,receipt_id,feedback_draft)
VALUES ('demo-pinha-redacao-rascunho',1,now()-interval '3 days',now()-interval '3 days','demo-student','demo-redacao-pinha','demo-student',
        '[{"kind":"link","name":"Biblioteca Pública do Paraná","url":"https://www.bpp.pr.gov.br/"}]',NULL,NULL,NULL),
       ('demo-pinha-relatorio-entregue',3,now()-interval '5 days',now()-interval '2 days','demo-rafael','demo-pinha-relatorio-fisica','demo-student',
        '[{"kind":"file","fileId":"demo-pinha-csv","name":"trajeto-onibus.csv"}]',now()-interval '4 days','demo-pinha-recibo-fisica',
        jsonb_build_object('comment','A tabela está certa. Explique por que 30 minutos correspondem a 0,5 hora.',
                          'grade',8,'author',jsonb_build_object('id','demo-rafael','name',(SELECT name FROM core.users WHERE id='demo-rafael')),'createdAt',now()-interval '2 days'))
ON CONFLICT (assessment_id,user_id) DO NOTHING;

WITH grades AS (
  SELECT jsonb_build_object('comment','Boa tese. Detalhe como a prefeitura acompanharia a circulação dos livros.','grade',800,'author',author,'createdAt',now()-interval '3 days') AS first,
         jsonb_build_object('comment','A proposta tem agente, ação e acompanhamento claros. No próximo texto, desenvolva um segundo argumento.','grade',880,'author',author,'createdAt',now()-interval '2 days') AS last
  FROM (SELECT jsonb_build_object('id',id,'name',name) AS author FROM core.users WHERE id='demo-helena') teacher
)
INSERT INTO core.submissions (id,revision,created_at,updated_at,updated_by,assessment_id,user_id,attachments,submitted_at,receipt_id,feedback_published,feedback_history)
SELECT 'demo-pinha-redacao-devolvida',6,now()-interval '6 days',now()-interval '2 days','demo-helena','demo-pinha-redacao-corrigida','demo-student',
       '[{"kind":"file","fileId":"demo-pinha-texto","name":"redacao-alex.txt"}]',now()-interval '5 days','demo-pinha-recibo-redacao',last,jsonb_build_array(first,last)
FROM grades;

INSERT INTO core.material_progress (id,revision,created_at,updated_at,updated_by,user_id,material_id,completed,last_access)
SELECT 'demo-pinha-progresso-' || m.id,1,now()-interval '6 days',now()-hours*interval '1 hour','demo-student','demo-student',m.id,done,now()-hours*interval '1 hour'
FROM (VALUES ('demo-pinha-graficos-aula',true,10),('demo-pinha-graficos-exercicio',false,1),
             ('demo-pinha-fisica-aula',true,21),('demo-pinha-fisica-revisao',true,18),
             ('demo-pinha-redacao-aula',true,25),('demo-pinha-redacao-revisao',false,20),
             ('demo-pinha-historia-aula',true,28),('demo-material-pdf',true,12),('demo-material-3',true,8)
) p(material_id,done,hours)
JOIN core.materials m ON m.id=p.material_id
ON CONFLICT (user_id,material_id) DO NOTHING;

INSERT INTO core.topics (id,revision,created_at,updated_at,last_activity_at,updated_by,author_id,class_id,subject_id,title,body,tags,target_type,target_id,attachment_id)
VALUES ('demo-pinha-forum-cinematica',2,now()-interval '4 days',now()-interval '2 hours',now()-interval '2 hours','demo-student','demo-student','demo-class','demo-pinha-fisica',
        'O que indica a inclinação da reta?','Anexei um gráfico com 9 km aos 15 minutos e 18 km aos 30 minutos. Como chego à velocidade média em km/h?','["cinemática","gráficos"]','material','demo-pinha-fisica-revisao','demo-pinha-jpg'),
       ('demo-pinha-forum-repertorio',1,now()-interval '3 hours',now()-interval '3 hours',now()-interval '3 hours','demo-student-2','demo-student-2','demo-class','demo-pinha-redacao',
        'Minha proposta resolve o problema do acesso à leitura?','Montei um esquema ligando o custo do trajeto à ideia de emprestar livros nos terminais. Que indicador vocês usariam para avaliar a proposta?','["redação","intervenção"]','material','demo-pinha-redacao-revisao','demo-pinha-webp'),
       ('demo-pinha-forum-enem',1,now()-interval '2 days',now()-interval '2 days',now()-interval '2 days','demo-student-2','demo-student-2','demo-class','demo-subject',
        'Como separar os trechos do gráfico?','Na questão do congestionamento, fiquei em dúvida sobre os intervalos em que o carro ficou parado. Qual é a leitura correta do eixo do tempo?','["enem","gráficos"]','question','enem-2017-68172',NULL);
INSERT INTO core.topic_replies (id,topic_id,revision,created_at,updated_at,updated_by,author_id,body)
VALUES ('demo-pinha-resposta-velocidade','demo-pinha-forum-cinematica',1,now()-interval '4 hours',now()-interval '4 hours','demo-rafael','demo-rafael',
        'A inclinação é a variação da posição dividida pela variação do tempo. Use 18 km ÷ 0,5 h e compare com 9 km ÷ 0,25 h. As duas contas dão 36 km/h.'),
       ('demo-pinha-resposta-repertorio','demo-pinha-forum-repertorio',1,now()-interval '1 hour',now()-interval '1 hour','demo-helena','demo-helena',
        'Acompanhe quantos usuários voltam para um segundo empréstimo. Você pode cruzar esse número com a localização dos terminais.');
UPDATE core.topics SET solution_reply_id='demo-pinha-resposta-velocidade' WHERE id='demo-pinha-forum-cinematica';
UPDATE core.topics SET last_activity_at=now()-interval '1 hour', updated_at=now()-interval '1 hour'
WHERE id='demo-pinha-forum-repertorio';
INSERT INTO core.topic_votes VALUES ('demo-pinha-resposta-velocidade','demo-student',now()-interval '2 hours');
INSERT INTO core.topic_reads VALUES ('demo-pinha-forum-cinematica','demo-student',now()-interval '2 hours'),
                                   ('demo-pinha-forum-repertorio','demo-student-2',now()-interval '3 hours');

INSERT INTO core.announcements (id,revision,created_at,updated_at,updated_by,created_by,class_id,subject_id,title,body,notify,occurrence)
VALUES ('demo-pinha-aviso-simulado',1,now()-interval '2 hours',now()-interval '2 hours','demo-admin','demo-admin','demo-class',NULL,
        'Simulado presencial da Pinha','Traga documento com foto e caneta esferográfica preta. Após a prova, anote quais temas precisam de revisão.',false,jsonb_build_object('date',current_date+6,'allDay',true)),
       ('demo-pinha-aviso-redacao',1,now()-interval '3 hours',now()-interval '3 hours','demo-helena','demo-helena','demo-class','demo-pinha-redacao',
        'Plantão de redação','Traga a introdução e pelo menos um argumento. Vamos trabalhar a reescrita em duplas.',false,jsonb_build_object('date',current_date+2,'time','19:00','allDay',false)),
       ('demo-pinha-aviso-fisica',1,now()-interval '4 hours',now()-interval '4 hours','demo-rafael','demo-rafael','demo-class','demo-pinha-fisica',
        'Gabarito comentado da aula de cinemática','Revise o cálculo em km/h no fórum e compare com a planilha do relatório.',false,NULL);

INSERT INTO core.attendance (id,revision,created_at,updated_at,updated_by,subject_id,class_date,class_time,records)
VALUES ('demo-pinha-chamada-fisica',1,now()-interval '7 days',now()-interval '7 days','demo-rafael','demo-pinha-fisica',current_date-7,'19:00','{"demo-student":true,"demo-student-2":false}'),
       ('demo-pinha-chamada-redacao',1,now()-interval '6 days',now()-interval '6 days','demo-helena','demo-pinha-redacao',current_date-6,'19:00','{"demo-student":false,"demo-student-2":true}'),
       ('demo-pinha-chamada-historia',1,now()-interval '4 days',now()-interval '4 days','demo-mauro','demo-pinha-historia',current_date-4,'19:00','{"demo-student":true,"demo-student-2":true}')
ON CONFLICT (subject_id,class_date,class_time) DO NOTHING;

INSERT INTO core.subject_publications (subject_id,publication_id)
SELECT a.subject_id,'material:' || m.id FROM core.materials m JOIN core.modules a ON a.id=m.module_id
WHERE m.id LIKE 'demo-pinha-%' AND a.withdrawn_at IS NULL
UNION ALL
SELECT m.subject_id,'assessment:' || a.id FROM core.assessments a JOIN core.modules m ON m.id=a.module_id
WHERE a.id LIKE 'demo-pinha-%' AND a.status='published' AND m.withdrawn_at IS NULL
UNION ALL
SELECT s.id,'notice:' || n.id FROM core.announcements n JOIN core.subjects s ON s.class_id=n.class_id AND (n.subject_id IS NULL OR n.subject_id=s.id)
WHERE n.id LIKE 'demo-pinha-%' AND n.withdrawn_at IS NULL
ON CONFLICT DO NOTHING;

INSERT INTO core.subject_visits (subject_id,user_id,seen_at,publication_ids)
SELECT s.id,'demo-student',coalesce((SELECT min(seen_at) FROM core.subject_visits WHERE user_id='demo-student'),now())-age*interval '1 hour',
       jsonb_build_array('material:' || s.id || '-aula')
FROM (VALUES ('demo-pinha-fisica',2),('demo-pinha-redacao',3),('demo-pinha-historia',4)) s(id,age)
ON CONFLICT DO NOTHING;

INSERT INTO core.demo_seed_state (seed_key) VALUES ('cursinho-pinha-v1');
\endif
COMMIT;
