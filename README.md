# AJA Digital Backend

O ambiente local conecta o frontend ao API Gateway, ao Core e ao Questions. O Core publica notificações no RabbitMQ para o worker Email, e os três serviços persistem os dados no PostgreSQL.

## Iniciar a demonstração

Tenha o Docker com Compose em execução, Node.js 22.6 ou superior com npm e os repositórios `aja-digital-backend` e `aja-digital-frontend` em pastas vizinhas.

1. No diretório `aja-digital-backend`, suba os serviços e aguarde a carga dos dados demonstrativos.

   ```powershell
   docker compose --env-file env.integrated.example -f compose.integrated.yaml -p aja-integrated up -d --build --wait
   ```

2. Em outro terminal, a partir do mesmo diretório, inicie o frontend integrado.

   ```powershell
   cd ../aja-digital-frontend
   npm ci
   npm run dev
   ```

3. Abra o [AJA Digital](http://127.0.0.1:3000). O [Gateway](http://127.0.0.1:3002/api/v1/health) atende a API e o [Mailpit](http://127.0.0.1:8025) recebe os e-mails locais. Use `127.0.0.1` no navegador para manter o mesmo host da API e do cookie de sessão.

No PowerShell, use `npm.cmd` se a política de execução bloquear `npm`. As portas 3000, 3002 e 8025 devem estar livres para esse ambiente. Para usar a versão estática na apresentação, rode `npm run build` no frontend e inicie a prévia com `$env:PORT='3000'; npm run preview`.

## Contas demonstrativas

Todas as contas usam a senha fictícia `AjaDemo-2026!`, exclusiva do ambiente local.

| Perfil | E-mail | Roteiro sugerido |
| --- | --- | --- |
| Administrador | `admin@aja.local.test` | Consulte usuários, turmas e matrículas. |
| Professora | `professora@aja.local.test` | Em Matemática, publique um quiz do acervo e confira o PDF e a devolutiva em rascunho do portfólio de Tomás. |
| Aluno | `aluno@aja.local.test` | Conta principal. Retome o simulado Enem, abra o diagnóstico corrigido, explore os anexos e consulte presenças e faltas na Turma Pinha. |
| Aluna | `bia@aja.local.test` | Use uma segunda matrícula para conferir a visão de outro aluno da turma. |
| Aluna | `lia@aja.local.test` | Na Turma Pinhão, retome o simulado de cinemática e entregue a reescrita fora do prazo. |
| Professor | `rafael@aja.local.test` | Consulte a chamada de Física e a resposta aceita no fórum de Matemática. |
| Professora | `helena@aja.local.test` | Consulte o plantão de Redação e abra Língua Portuguesa na Turma Sapé para publicar a primeira aula. |

Para acrescentar o currículo a um volume de uma versão anterior, rode `docker compose --env-file env.integrated.example -f compose.integrated.yaml -p aja-integrated run --rm --no-deps demo-seed` com os serviços ativos. As datas dos novos cenários são relativas à primeira aplicação do lote.

Para conferir a entrega de e-mails, publique como professora um aviso de Matemática com a opção de notificação marcada e consulte a caixa do Mailpit.

## Encerrar

Interrompa o frontend com `Ctrl+C` e rode o comando abaixo no diretório do backend.

```powershell
docker compose --env-file env.integrated.example -f compose.integrated.yaml -p aja-integrated down
```

O comando preserva o volume do PostgreSQL. Para repetir a apresentação com os mesmos dados, use o mesmo nome de projeto Compose e o mesmo arquivo de ambiente.

## Desenvolvimento

Para usar outras portas ou desativar a carga demonstrativa (`DEMO_SEED_ENABLED=false`), copie `env.integrated.example` para `.env.integrated` e passe a cópia em `--env-file`. Ao mudar a origem do frontend, ajuste `API_ALLOWED_ORIGINS` e `EMAIL_ACTION_BASE_URL`. Ao mudar a URL pública da API, ajuste `CORE_PUBLIC_API_URL`.

Para enviar pelo Resend, configure `EMAIL_PROVIDER_MODE=resend`, `EMAIL_PROVIDER_URL=https://api.resend.com/emails` e um domínio de remetente verificado em `EMAIL_PROVIDER_FROM`. Forneça `EMAIL_PROVIDER_TOKEN` pelo ambiente ou gerenciador de segredos.

Os testes de integração usam JDK 21 e Docker. Rode `./gradlew test` no diretório de cada serviço (ou `gradlew.bat test` no Windows). Na raiz, `python3 scripts/check-gateway-routes.py` verifica as rotas do gateway contra o contrato público.

## Serviços e API

- **Core** mantém identidade, sessões, autorização acadêmica, arquivos e snapshots de avaliações. Registra os eventos de notificação em um outbox transacional e os publica no RabbitMQ.
- **Questions** mantém o acervo e fornece snapshots por uma interface privada. Consulta o Core por HTTP autenticado para validar sessão e autorização de prática.
- **Email** consome os eventos do Core pelo RabbitMQ e mantém o estado de entrega.

Cada serviço usa seu próprio schema e sua própria role no PostgreSQL. O gateway encaminha as rotas públicas de `/api/v1`, que usam o cookie de sessão `aja_session`. Consulte o [contrato OpenAPI](docs/http/openapi.json) para os endpoints, parâmetros e respostas.
