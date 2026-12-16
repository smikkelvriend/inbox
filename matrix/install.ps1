# Inbox — installeert of werkt bij: je eigen Matrix-server met WhatsApp, Instagram, Messenger en Signal.
# Gebruik (Windows PowerShell):
#   irm https://raw.githubusercontent.com/smikkelvriend/inbox/main/matrix/install.ps1 | iex
# Opnieuw uitvoeren = bijwerken. Je berichten en instellingen blijven bewaard.
# 'Continue': Windows PowerShell 5.1 zou anders stoppen op elke regel die docker naar stderr schrijft.
# Fouten worden per commando gecontroleerd via `$LASTEXITCODE.
$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'

function Install-InboxMatrix {
    $Repo = 'smikkelvriend/inbox'
    $Dir = if ($env:INBOX_MATRIX_DIR) { $env:INBOX_MATRIX_DIR } else { Join-Path $HOME 'inbox-matrix' }
    function Say($m) { Write-Host "`n==> $m" -ForegroundColor Cyan }
    function Fail($m) { Write-Host "`nFout: $m" -ForegroundColor Red; throw 'gestopt' }
    function Compose { & docker compose @args; if ($LASTEXITCODE -ne 0) { throw "docker compose $($args -join ' ') mislukte" } }
    function ComposeQuiet { $o = & docker compose @args 2>$null; $o -join "`n" }

    # 1. Docker
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        Say 'Docker Desktop is niet geïnstalleerd.'
        if (-not (Get-Command winget -ErrorAction SilentlyContinue)) {
            Fail 'Installeer Docker Desktop via https://www.docker.com/products/docker-desktop/ en voer dit commando daarna opnieuw uit.'
        }
        $a = Read-Host 'Docker Desktop nu installeren met winget? [j/N]'
        if ($a -ne 'j') { Fail 'Installeer Docker Desktop en voer dit commando opnieuw uit.' }
        winget install -e --id Docker.DockerDesktop --accept-package-agreements --accept-source-agreements
        Fail 'Docker Desktop is geïnstalleerd. Herstart je pc, open Docker Desktop één keer (accepteer de voorwaarden) en voer dit commando daarna opnieuw uit.'
    }
    & docker info *> $null
    if ($LASTEXITCODE -ne 0) { Fail 'Docker draait niet. Open Docker Desktop, wacht tot het groen is en voer dit commando opnieuw uit.' }
    & docker compose version *> $null
    if ($LASTEXITCODE -ne 0) { Fail "'docker compose' ontbreekt. Werk Docker Desktop bij." }

    # 2. Bestanden ophalen (je gegevens staan in Docker-volumes en worden niet aangeraakt)
    New-Item -ItemType Directory -Force -Path $Dir | Out-Null
    if ($env:INBOX_SOURCE) {
        Copy-Item -Recurse -Force (Join-Path $env:INBOX_SOURCE '*') $Dir
    } else {
        Say "Bestanden downloaden naar $Dir"
        $tgz = Join-Path ([IO.Path]::GetTempPath()) 'inbox-matrix.tar.gz'
        try { Invoke-WebRequest -UseBasicParsing "https://codeload.github.com/$Repo/tar.gz/refs/heads/main" -OutFile $tgz -ErrorAction Stop }
        catch { Fail "Downloaden mislukt. Staat de repository $Repo op openbaar?" }
        & tar -xzf $tgz -C $Dir --strip-components=2 'inbox-main/matrix'
        if ($LASTEXITCODE -ne 0) { Fail 'Uitpakken mislukt.' }
        Remove-Item $tgz -ErrorAction SilentlyContinue
    }
    Set-Location $Dir
    $envFile = Join-Path $Dir '.env'
    if (-not (Test-Path $envFile)) { [IO.File]::WriteAllText($envFile, '') }
    function Get-EnvValue($k) {
        $l = Get-Content $envFile | Where-Object { $_ -match "^$k=" } | Select-Object -Last 1
        if ($l) { $l.Substring($k.Length + 1) } else { '' }
    }
    function Set-EnvValue($k, $v) {
        $lines = @(Get-Content $envFile | Where-Object { $_ -and $_ -notmatch "^$k=" }) + "$k=$v"
        # UTF-8 zonder BOM en met LF-regeleinden, zodat docker compose het goed leest.
        [IO.File]::WriteAllText($envFile, (($lines -join "`n") + "`n"))
    }

    Say 'Images ophalen (de eerste keer duurt dit een paar minuten)'
    Compose pull -q

    # 3. Tailscale en de servernaam
    $ServerName = Get-EnvValue 'SERVER_NAME'
    if (-not $ServerName) {
        if ($env:INBOX_SERVER_NAME) { $ServerName = $env:INBOX_SERVER_NAME }
        else {
            Say 'Tailscale starten'
            Compose up -d tailscale
            $shown = ''; $status = $null
            for ($i = 0; $i -lt 300; $i++) {
                $json = ComposeQuiet exec -T tailscale tailscale status --peers=false --json
                try { $status = $json | ConvertFrom-Json } catch { $status = $null }
                if ($status -and $status.BackendState -eq 'Running') { break }
                $url = if ($status -and $status.AuthURL) { $status.AuthURL } else {
                    $m = [regex]::Matches((ComposeQuiet logs tailscale), 'https://login\.tailscale\.com/a/[A-Za-z0-9]+')
                    if ($m.Count) { $m[$m.Count - 1].Value } else { '' }
                }
                if ($url -and $url -ne $shown) {
                    Say 'Log in bij Tailscale (of maak gratis een account). De link opent in je browser:'
                    Write-Host "`n    $url`n"
                    try { Start-Process $url } catch { }
                    Write-Host 'Wachten tot je bent ingelogd...'
                    $shown = $url
                }
                Start-Sleep -Seconds 2
            }
            if (-not $status -or $status.BackendState -ne 'Running') { Fail 'Tailscale is niet gestart. Voer dit commando opnieuw uit.' }
            $ServerName = $status.Self.DNSName.TrimEnd('.')
        }
        Set-EnvValue 'SERVER_NAME' $ServerName
    }
    Say "Servernaam: $ServerName"

    # 4. Je account
    $User = Get-EnvValue 'MATRIX_USER'
    $NewPassword = ''
    if (-not $User) {
        $User = "$env:INBOX_USER"
        while ($User -notmatch '^[a-z0-9._=-]+$') { $User = (Read-Host 'Kies een gebruikersnaam (kleine letters en cijfers)').ToLower() }
        $NewPassword = if ($env:INBOX_PASSWORD) { $env:INBOX_PASSWORD } else {
            $chars = [char[]]'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
            $bytes = New-Object byte[] 20
            [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
            -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })
        }
        Set-EnvValue 'MATRIX_USER' $User
    }
    $Admin = "@${User}:$ServerName"

    # 5. Configuratie maken (alleen wat nog ontbreekt)
    Say 'Configuratie maken'
    Compose run --rm --no-deps -T -e "SERVER_NAME=$ServerName" --entrypoint python synapse /setup/synapse-setup.py
    foreach ($b in 'whatsapp', 'meta', 'signal') {
        Compose run --rm --no-deps -T -e "SERVER_NAME=$ServerName" -e "ADMIN=$Admin" --entrypoint sh $b /setup/bridge-setup.sh $b
    }

    # 6. Starten
    Say 'Server en bridges starten'
    & docker compose up -d --remove-orphans --wait synapse
    if ($LASTEXITCODE -ne 0) { Fail "Synapse start niet. Bekijk: docker compose -f `"$Dir\docker-compose.yml`" logs synapse" }
    Compose up -d --remove-orphans

    if ($NewPassword) {
        $out = & docker compose exec -T synapse register_new_matrix_user -c /data/homeserver.yaml -u $User -p $NewPassword -a http://localhost:8008 2>&1
        if ($LASTEXITCODE -ne 0) { Write-Host ($out -join "`n"); Fail 'Account aanmaken mislukt.' }
    }

    Write-Host ''
    Write-Host '============================================================' -ForegroundColor Green
    Write-Host ' Inbox draait.' -ForegroundColor Green
    Write-Host '============================================================' -ForegroundColor Green
    Write-Host " Server:          https://$ServerName"
    Write-Host " Gebruikersnaam:  $User"
    if ($NewPassword) { Write-Host " Wachtwoord:      $NewPassword   <- schrijf dit op, het wordt niet opnieuw getoond" -ForegroundColor Yellow }
    Write-Host @"

 Eenmalig:
 1. Zet in Tailscale HTTPS aan: https://login.tailscale.com/admin/dns
    -> "HTTPS Certificates" -> Enable.
 2. Installeer op je telefoon Tailscale en log in met hetzelfde account.
 3. Installeer Element (Play Store / App Store). Kies "Andere server",
    vul https://$ServerName in en log in.
 4. Start een chat met deze bots en stuur "login":
      @whatsappbot:$ServerName   (scan de QR-code met WhatsApp)
      @metabot:$ServerName       (kies Instagram of Messenger)
      @signalbot:$ServerName     (scan de QR-code met Signal)

 Zorg dat Docker Desktop start als je inlogt (Docker Desktop -> Settings ->
 General -> "Start Docker Desktop when you sign in"), dan start Inbox vanzelf.
 Bijwerken: voer hetzelfde installatiecommando opnieuw uit.
============================================================
"@
}

try { Install-InboxMatrix } catch { if ($_.Exception.Message -ne 'gestopt') { Write-Host "`nFout: $($_.Exception.Message)" -ForegroundColor Red } }
