#!/bin/sh
set -eu
if [ "${DEMO_SEED_ENABLED:-true}" != "true" ]; then
  echo 'Demo seed disabled by DEMO_SEED_ENABLED'
  exit 0
fi
local_hash='$argon2id$v=19$m=16384,t=2,p=1$bSxL011Gzw7FgUPKayTZfA$97u/Rf7zyF7lWMDuN8hr1oP+wNbXXSnrtn0YtcSOLTA'
export DEMO_ADMIN_PASSWORD_HASH="${DEMO_ADMIN_PASSWORD_HASH:-$local_hash}"
export DEMO_TEACHER_PASSWORD_HASH="${DEMO_TEACHER_PASSWORD_HASH:-$local_hash}"
export DEMO_STUDENT_PASSWORD_HASH="${DEMO_STUDENT_PASSWORD_HASH:-$local_hash}"
export DEMO_PDF_BASE64="$(base64 /opt/aja/demo/assets/proporcoes.pdf | tr -d '\n')"
export DEMO_GROUPS_BASE64="$(base64 /opt/aja/demo/assets/grupos.png | tr -d '\n')"
export DEMO_PHYSICS_BASE64="$(base64 /opt/aja/demo/assets/trajeto-onibus.jpg | tr -d '\n')"
export DEMO_WRITING_BASE64="$(base64 /opt/aja/demo/assets/plano-redacao.webp | tr -d '\n')"
export PGPASSWORD="$CORE_DATABASE_PASSWORD"
psql -X -v ON_ERROR_STOP=1 -h postgres -U core -d aja -f /opt/aja/demo/core.sql -f /opt/aja/demo/cursinho.sql -f /opt/aja/demo/enem/core.sql
export PGPASSWORD="$QUESTIONS_DATABASE_PASSWORD"
psql -X -v ON_ERROR_STOP=1 -h postgres -U questions -d aja -f /opt/aja/demo/enem/questions.sql
export PGPASSWORD="$CORE_DATABASE_PASSWORD"
psql -X -v ON_ERROR_STOP=1 -h postgres -U core -d aja -f /opt/aja/demo/pinha.sql
