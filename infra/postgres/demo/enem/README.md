# Questões do Enem no AJA Digital

O seed inclui 120 questões da primeira aplicação regular, nos cadernos azuis de 2017 a 2021. São seis questões por área por ano, duas de cada dificuldade. As 26 figuras incluem mapas, gráficos, diagramas e outros recursos visuais nas quatro áreas e nos três níveis de dificuldade. Elas ficam no serviço Core com descrição acessível. O serviço Questions guarda o enunciado, as cinco alternativas, o índice do gabarito, a resolução e a referência da imagem.

## Inicialização

O Compose integrado chama o seed após as migrações. O Compose de produção usa o mesmo script após preparar sua configuração de demonstração. Ambos leem os CSVs empacotados, inclusive os bytes das imagens. A carga não requer Python nem acesso à internet. O lote tem um marcador próprio em cada serviço. Em volumes que já receberam o lote anterior, a carga reaproveita os itens idênticos e retira do catálogo ativo os 21 itens substituídos, preservando seus registros e os snapshots existentes. A inserção é transacional por serviço. Uma colisão de ID com conteúdo divergente interrompe a transação. Se só a etapa das imagens tiver terminado, a execução seguinte retoma a das questões.

Os três exemplos do acervo demonstrativo anterior ao Enem são retirados do catálogo ativo. A conta `aluno@aja.local.test` tem um simulado em andamento e um diagnóstico corrigido com questões deste lote. As tentativas já registradas conservam seus próprios snapshots.

Para aplicar a um ambiente local já iniciado, na raiz de aja-digital-full:

```sh
docker compose run --rm --no-deps demo-seed
```

## Origem e curadoria

* O Inep publica [cadernos e gabaritos](https://www.gov.br/inep/pt-br/areas-de-atuacao/avaliacao-e-exames-educacionais/enem/provas-e-gabaritos) e [microdados do exame](https://www.gov.br/inep/pt-br/acesso-a-informacao/dados-abertos/microdados/enem). Um item fica identificado pelo ano e pelo código oficial. A curadoria registra também caderno, número impresso, página e letra do gabarito.
* A transcrição e os recortes de figuras são da [API ENEM, revisão fixa](https://github.com/yunger7/enem-api/tree/938c56fbd3b391e03d93316c920a90c3e54842e5/public). Os textos foram comparados com os [PDFs dos cadernos azuis](https://github.com/Twyck/simulado-enem/tree/b8d431e9c41d5e873f0517d0fcc96cfacb915a62/provas). Os ajustes de transcrição estão em `ajustes.json`. Os hashes dos PDFs conferidos estão em `fontes.json`.
* As cinco tabelas de itens vêm do [espelho dos microdados no Zenodo](https://zenodo.org/records/18801899). O extrator verifica SHA-256 e cruza área, código do caderno, posição, código do item e gabarito. O campo de dificuldade usa os tercis inclusivos do parâmetro b entre os itens válidos do caderno azul regular de cada área e edição. Valores iguais ao primeiro ou segundo corte ficam na faixa inferior correspondente. Os valores e os cortes ficam em `questoes.csv` para auditoria.
* Matérias, temas, resoluções e descrições de imagens são editoriais do AJA. As faixas fácil, média e difícil permitem filtrar o acervo. Elas expressam dificuldade relativa dentro da área e edição.

## Reconstrução dos CSVs

Com Python 3.10 ou posterior, a partir desta pasta:

```sh
python extrair.py --cache /caminho/para/cache --output /caminho/para/conferencia
```

Na primeira execução o extrator baixa as fontes para o cache. Nas seguintes, reutiliza os mesmos arquivos e verifica sua integridade. Compare os dois CSVs gerados com os distribuídos. Uma nova seleção editorial exige outro identificador de lote e revisão explícita de IDs já publicados. Isso preserva o conteúdo usado nos questionários anteriores.
