param(
    [string]$Project = 'aja-int03-acceptance',
    [int]$Port = 33123
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$envFile = Join-Path $env:TEMP "$Project.env"
$sampleEnv = Get-Content (Join-Path $root 'env.integrated.example') -Raw
$sampleEnv = $sampleEnv -replace '(?m)^GATEWAY_PORT=.*$', "GATEWAY_PORT=$Port"
$sampleEnv = $sampleEnv -replace 'CORE_PUBLIC_API_URL=http://127.0.0.1:3002/api/v1', "CORE_PUBLIC_API_URL=http://127.0.0.1:$Port/api/v1"
Set-Content -Path $envFile -Value $sampleEnv -Encoding ascii
Push-Location $root
try {
    docker compose --env-file $envFile -f compose.integrated.yaml -p $Project rm --force demo-seed | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not remove the prior one-shot seed container' }
    docker compose --env-file $envFile -f compose.integrated.yaml -p $Project up --build --wait
    if ($LASTEXITCODE -ne 0) { throw 'Integrated Compose did not become ready' }

    $headers = @{ Origin = 'http://127.0.0.1:3000' }
    $health = Invoke-RestMethod "http://127.0.0.1:$Port/api/v1/health"
    foreach ($account in @(
        @{ Email = 'admin@aja.local.test'; Role = 'admin' },
        @{ Email = 'professora@aja.local.test'; Role = 'teacher' },
        @{ Email = 'aluno@aja.local.test'; Role = 'student' }
    )) {
        $session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
        $login = @{ email = $account.Email; password = 'AjaDemo-2026!' } | ConvertTo-Json
        Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:$Port/api/v1/auth/login" -ContentType 'application/json' -Body $login -WebSession $session -Headers $headers | Out-Null
        $dashboard = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/me/dashboard" -WebSession $session -Headers $headers
        if ($account.Role -eq 'admin' -and $dashboard.studentCount -lt 1) { throw 'Admin dashboard has no enrolled students' }
        if ($account.Role -eq 'teacher' -and $dashboard.pendingFeedbackCount -lt 1) { throw 'Teacher dashboard has no pending feedback' }
        $cookies = @($session.Cookies.GetCookies([uri]"http://127.0.0.1:$Port/api/v1"))
        if ($cookies.Count -ne 1 -or $cookies[0].Name -ne 'aja_session') { throw "Login did not issue aja_session for $($account.Role)" }
    }

    $questionSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $login = @{ email = 'aluno@aja.local.test'; password = 'AjaDemo-2026!' } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:$Port/api/v1/auth/login" -ContentType 'application/json' -Body $login -WebSession $questionSession -Headers $headers | Out-Null
    $questions = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/questions" -WebSession $questionSession -Headers $headers
    if (-not $questions) { throw 'Question catalogue returned no demo records' }
    $legacy = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/questions?institution=Acervo%20demonstrativo%20AJA" -WebSession $questionSession -Headers $headers
    if ($legacy.total -ne 0) { throw 'Questões antigas ainda aparecem no acervo' }
    $illustrated = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/questions/enem-2017-68172" -WebSession $questionSession -Headers $headers
    if ($illustrated.image.src -notlike "*:$Port/api/v1/files/enem-2017-68172-fig/content") { throw 'A figura do Enem não aponta para o gateway' }
    Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/attempts/demo-attempt/result" -WebSession $questionSession -Headers $headers | Out-Null
    foreach ($path in @('/attendance', '/calendar', '/topics', '/materials')) {
        Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1$path" -WebSession $questionSession -Headers $headers | Out-Null
    }
    $feedbackSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $feedbackLogin = @{ email = 'bia@aja.local.test'; password = 'AjaDemo-2026!' } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:$Port/api/v1/auth/login" -ContentType 'application/json' -Body $feedbackLogin -WebSession $feedbackSession -Headers $headers | Out-Null
    $teacherSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $teacherLogin = @{ email = 'professora@aja.local.test'; password = 'AjaDemo-2026!' } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:$Port/api/v1/auth/login" -ContentType 'application/json' -Body $teacherLogin -WebSession $teacherSession -Headers $headers | Out-Null
    $published = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/submissions/demo-submission" -WebSession $teacherSession -Headers $headers
    if ($published.feedbackPublished.author.id -ne 'demo-teacher' -or $published.feedbackHistory.Count -lt 1) { throw 'Published feedback author or history is missing' }
    $assessment = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/assessments/demo-draft" -WebSession $teacherSession -Headers $headers
    $patchHeaders = @{ Origin = 'http://127.0.0.1:3000'; 'Idempotency-Key' = [guid]::NewGuid().ToString() }
    $question = $assessment.questions[0]
    $selection = if ($question.origin -eq 'bank') {
        @{ source = 'bank'; questionId = $question.id }
    } else {
        @{
            source = 'authored'
            clientKey = 'demo-authored-1'
            questionId = $question.id
            question = @{
                subject = $question.subject
                topic = $question.topic
                difficulty = $question.difficulty
                institution = $question.institution
                year = $question.year
                statement = $question.statement
                options = $question.options
                image = $question.image
                correct = $question.correct
                explanation = $question.explanation
            }
        }
    }
    $patchBody = @{ expectedRevision = $assessment.revision; questions = @($selection) } | ConvertTo-Json -Depth 10
    Invoke-RestMethod -Method Patch -Uri "http://127.0.0.1:$Port/api/v1/assessments/demo-draft" -ContentType 'application/json' -Body $patchBody -WebSession $teacherSession -Headers $patchHeaders | Out-Null
    foreach ($asset in @(
        @{ Id = 'demo-file-pdf'; Name = 'proporcoes.pdf' },
        @{ Id = 'enem-2017-68172-fig'; Name = 'enem-2017-68172-fig.png' },
        @{ Id = 'demo-pinha-jpg'; Name = 'trajeto-onibus.jpg' },
        @{ Id = 'demo-pinha-webp'; Name = 'plano-redacao.webp' },
        @{ Id = 'demo-pinha-csv'; Name = 'trajeto-onibus.csv' },
        @{ Id = 'demo-pinha-texto'; Name = 'redacao-alex.txt' }
    )) {
        $assetPath = Join-Path $env:TEMP "$Project-$($asset.Id).bin"
        $file = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/files/$($asset.Id)" -WebSession $questionSession -Headers $headers
        Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/v1/files/$($asset.Id)/content" -WebSession $questionSession -Headers $headers -OutFile $assetPath
        if ($file.name -ne $asset.Name -or $file.size -le 0 -or (Get-Item $assetPath).Length -ne $file.size) { throw "Arquivo incorreto: $($asset.Id)" }
        Remove-Item $assetPath -ErrorAction SilentlyContinue
    }

    $base = "http://127.0.0.1:$Port/api/v1"
    $pinha = Invoke-RestMethod "$base/me/dashboard" -WebSession $questionSession -Headers $headers
    if ($pinha.subjects[0].name -ne 'Matemática' -or $pinha.completedMaterials -lt 5 -or -not $pinha.resume) { throw 'O painel principal da Pinha está incompleto' }
    $simulado = Invoke-RestMethod "$base/attempts/demo-pinha-tentativa-enem" -WebSession $questionSession -Headers $headers
    if ($simulado.submittedAt -or $simulado.questionOrder.Count -ne 3 -or $simulado.answers.PSObject.Properties.Count -lt 1) { throw 'Simulado em andamento inválido' }
    $diagnostico = Invoke-RestMethod "$base/attempts/demo-pinha-resultado-enem/result" -WebSession $questionSession -Headers $headers
    if ($diagnostico.score -ne 6.67 -or $diagnostico.maxScore -ne 10) { throw 'Resultado Enem da Pinha inválido' }
    $rascunho = Invoke-RestMethod "$base/submissions/demo-pinha-redacao-rascunho" -WebSession $questionSession -Headers $headers
    $redacao = Invoke-RestMethod "$base/submissions/demo-pinha-redacao-devolvida" -WebSession $questionSession -Headers $headers
    if ($rascunho.submittedAt -or $redacao.feedbackPublished.grade -ne 880) { throw 'Rascunho ou devolutiva de redação ausente' }
    $relatorio = Invoke-RestMethod "$base/submissions/demo-pinha-relatorio-entregue" -WebSession $questionSession -Headers $headers
    $tarefa = Invoke-RestMethod "$base/assessments/demo-pinha-relatorio-fisica" -WebSession $questionSession -Headers $headers
    if (-not $tarefa.allowLate -or -not $relatorio.receipt.id -or ([DateTimeOffset]$relatorio.submittedAt) -le ([DateTimeOffset]$tarefa.deadline)) { throw 'Entrega em atraso da Pinha inválida' }
    $pinhaAttendance = Invoke-RestMethod "$base/attendance" -WebSession $questionSession -Headers $headers
    if ($pinhaAttendance.items.present -notcontains $true -or $pinhaAttendance.items.present -notcontains $false) { throw 'A conta principal precisa de presenças e faltas' }
    $pinhaTopic = Invoke-RestMethod "$base/topics/demo-pinha-forum-cinematica" -WebSession $questionSession -Headers $headers
    if ($pinhaTopic.attachment.id -ne 'demo-pinha-jpg' -or -not $pinhaTopic.replies[0].accepted) { throw 'Tópico ilustrado e resolvido da Pinha ausente' }
    $lia = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $liaLogin = @{ email = 'lia@aja.local.test'; password = 'AjaDemo-2026!' } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "$base/auth/login" -ContentType 'application/json' -Body $liaLogin -WebSession $lia -Headers $headers | Out-Null
    $classes = Invoke-RestMethod "$base/classes" -WebSession $lia -Headers $headers
    $subjects = Invoke-RestMethod "$base/subjects" -WebSession $lia -Headers $headers
    if ($classes.total -ne 1 -or $classes.items[0].name -ne 'Turma Pinhão' -or $subjects.total -lt 12) { throw 'Escopo curricular inválido para Lia' }
    $liaDashboard = Invoke-RestMethod "$base/me/dashboard" -WebSession $lia -Headers $headers
    if ($liaDashboard.subjects[0].id -ne 'demo-pinhao-matematica') { throw 'O histórico inicial de Lia não começa por Matemática' }
    $attempt = Invoke-RestMethod "$base/attempts/demo-tentativa-lia" -WebSession $lia -Headers $headers
    if ($attempt.submittedAt -or $attempt.questionOrder.Count -ne 2 -or $attempt.answers.'demo-velocidade' -ne 2) { throw 'Tentativa em andamento inválida' }
    $draft = Invoke-RestMethod "$base/submissions/demo-rascunho-lia" -WebSession $lia -Headers $headers
    $work = Invoke-RestMethod "$base/assessments/demo-redacao-pinhao" -WebSession $lia -Headers $headers
    if ($draft.submittedAt -or -not $work.allowLate -or ([DateTimeOffset]$work.deadline) -ge [DateTimeOffset]::Now) { throw 'Cenário de reescrita fora do prazo inválido' }
    $review = Invoke-RestMethod "$base/submissions/demo-entrega-tomas" -WebSession $teacherSession -Headers $headers
    if ($review.feedbackDraft.grade -ne 8 -or $review.feedbackPublished -or $review.attachments[0].fileId -ne 'demo-portfolio-pdf') { throw 'Correção em rascunho ou anexo ausente' }
    $topic = Invoke-RestMethod "$base/topics/demo-duvida-razao" -WebSession $lia -Headers $headers
    if ($topic.attachment.id -ne 'demo-figura-forum' -or -not $topic.replies[0].accepted) { throw 'Dúvida resolvida sem resposta ou figura' }
    $visit = Invoke-RestMethod "$base/subjects/demo-pinhao-fisica/visits" -WebSession $lia -Headers $headers
    if (-not $visit.hasUpdates -or $visit.seenPublicationIds -notcontains 'material:demo-pinhao-fisica-aula') { throw 'Projeção de novidades incompleta' }
    $history = Invoke-RestMethod "$base/attendance" -WebSession $lia -Headers $headers
    if ($history.items.present -notcontains $true -or $history.items.present -notcontains $false) { throw 'Histórico de frequência de Lia incompleto' }
    $returned = Invoke-RestMethod "$base/submissions/demo-submission" -WebSession $feedbackSession -Headers $headers
    if ($returned.feedbackPublished.grade -ne 9 -or $returned.attachments[0].kind -ne 'file') { throw 'Devolutiva da feira ou planilha de Bia ausente' }
    try {
        Invoke-RestMethod "$base/subjects/demo-pinhao-fisica" -WebSession $questionSession -Headers $headers | Out-Null
        throw 'Aluno da Pinha conseguiu acessar disciplina da Pinhão'
    } catch {
        if ([int]$_.Exception.Response.StatusCode -ne 404) { throw }
    }

    function Get-SeedSnapshot {
        $query = @'
SELECT (SELECT count(*) FROM core.classes), (SELECT count(*) FROM core.subjects),
       (SELECT count(*) FROM core.materials), (SELECT count(*) FROM core.assessments),
       (SELECT count(*) FROM core.assessment_questions), (SELECT count(*) FROM core.submissions),
       (SELECT count(*) FROM core.topics), (SELECT count(*) FROM core.subject_publications),
       (SELECT md5(string_agg(to_jsonb(u)::text, ',' ORDER BY u.id)) FROM core.users u);
'@
        $result = $query | docker compose --env-file $envFile -f compose.integrated.yaml -p $Project exec -T postgres psql -X -U core -d aja -At -v ON_ERROR_STOP=1
        if ($LASTEXITCODE -ne 0 -or -not $result) { throw 'Falha ao consultar o seed' }
        return $result.Trim()
    }
    $before = Get-SeedSnapshot
    docker compose --env-file $envFile -f compose.integrated.yaml -p $Project run --rm --no-deps demo-seed
    if ($LASTEXITCODE -ne 0) { throw 'Second seed run failed' }
    if ($before -ne (Get-SeedSnapshot)) { throw 'A segunda carga alterou os dados ou os usuários' }

    Write-Output "INT-03 accepted. Gateway: http://127.0.0.1:$Port/api/v1. Demo accounts share password AjaDemo-2026!. Compose project $Project remains running."
}
finally {
    Pop-Location
    Write-Output "Compose environment file: $envFile"
}
