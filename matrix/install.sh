#!/usr/bin/env bash
# Inbox — installeert of werkt bij: je eigen Matrix-server met WhatsApp, Instagram, Messenger en Signal.
# Gebruik (Mac/Linux):  curl -fsSL https://raw.githubusercontent.com/smikkelvriend/inbox/main/matrix/install.sh | bash
# Opnieuw uitvoeren = bijwerken. Je berichten en instellingen blijven bewaard.
set -euo pipefail

REPO="smikkelvriend/inbox"
DIR="${INBOX_MATRIX_DIR:-$HOME/inbox-matrix}"
say()  { printf '\n\033[1;34m==>\033[0m %s\n' "$*"; }
fail() { printf '\n\033[1;31mFout:\033[0m %s\n' "$*" >&2; exit 1; }
ask()  { local a; read -r -p "$1" a < /dev/tty || true; printf '%s' "$a"; }

# 1. Docker
if ! command -v docker >/dev/null 2>&1; then
    case "$(uname -s)" in
        Darwin) fail "Docker is niet geïnstalleerd. Installeer Docker Desktop (https://www.docker.com/products/docker-desktop/) of OrbStack, start het en voer dit commando opnieuw uit." ;;
        *) say "Docker is niet geïnstalleerd."
           [ "$(ask 'Docker nu installeren met het officiële script van docker.com? [j/N] ')" = j ] || fail "Installeer Docker en voer dit commando opnieuw uit."
           curl -fsSL https://get.docker.com | sudo sh
           sudo usermod -aG docker "$USER" || true
           fail "Docker is geïnstalleerd. Log uit en weer in (of herstart), en voer dit commando daarna opnieuw uit." ;;
    esac
fi
docker info >/dev/null 2>&1 || fail "Docker draait niet. Start Docker (Desktop) en voer dit commando opnieuw uit."
docker compose version >/dev/null 2>&1 || fail "'docker compose' ontbreekt. Werk Docker bij naar een recente versie."

# 2. Bestanden ophalen (de map met je gegevens wordt niet aangeraakt: die staan in Docker-volumes)
mkdir -p "$DIR"
if [ -n "${INBOX_SOURCE:-}" ]; then
    cp -R "$INBOX_SOURCE"/. "$DIR"/
else
    say "Bestanden downloaden naar $DIR"
    curl -fsSL "https://codeload.github.com/$REPO/tar.gz/refs/heads/main" | tar -xz -C "$DIR" --strip-components=2 "inbox-main/matrix" \
        || fail "Downloaden mislukt. Staat de repository $REPO op openbaar?"
fi
cd "$DIR"
touch .env
getenv() { grep -E "^$1=" .env | tail -n 1 | cut -d= -f2- || true; }
setenv() { grep -vE "^$1=" .env > .env.tmp || true; printf '%s=%s\n' "$1" "$2" >> .env.tmp; mv .env.tmp .env; }

say "Images ophalen (de eerste keer duurt dit een paar minuten)"
docker compose pull -q

# 3. Tailscale en de servernaam
SERVER_NAME="$(getenv SERVER_NAME)"
if [ -z "$SERVER_NAME" ]; then
    if [ -n "${INBOX_SERVER_NAME:-}" ]; then
        SERVER_NAME="$INBOX_SERVER_NAME"
    else
        say "Tailscale starten"
        docker compose up -d tailscale
        shown=""
        for _ in $(seq 1 300); do
            status="$(docker compose exec -T tailscale tailscale status --peers=false --json 2>/dev/null || true)"
            if printf '%s' "$status" | grep -q '"BackendState": *"Running"'; then break; fi
            url="$(printf '%s' "$status" | grep -o '"AuthURL": *"https://[^"]*"' | sed 's/.*"\(https:[^"]*\)"$/\1/' || true)"
            [ -n "$url" ] || url="$(docker compose logs tailscale 2>/dev/null | grep -o 'https://login.tailscale.com/a/[A-Za-z0-9]*' | tail -n 1 || true)"
            if [ -n "$url" ] && [ "$url" != "$shown" ]; then
                say "Log in bij Tailscale (of maak gratis een account) via deze link:"
                printf '\n    %s\n\n' "$url"
                (command -v open >/dev/null && open "$url") || (command -v xdg-open >/dev/null && xdg-open "$url" >/dev/null 2>&1) || true
                echo "Wachten tot je bent ingelogd..."
                shown="$url"
            fi
            sleep 2
        done
        SERVER_NAME="$(printf '%s' "$status" | grep -o '"DNSName": *"[^"]*"' | head -n 1 | sed 's/.*"\([^"]*\)"$/\1/; s/\.$//')"
        [ -n "$SERVER_NAME" ] || fail "Tailscale is niet gestart. Voer dit commando opnieuw uit."
    fi
    setenv SERVER_NAME "$SERVER_NAME"
fi
say "Servernaam: $SERVER_NAME"

# 4. Je account
USERNAME="$(getenv MATRIX_USER)"
NEW_PASSWORD=""
if [ -z "$USERNAME" ]; then
    USERNAME="${INBOX_USER:-}"
    while ! printf '%s' "$USERNAME" | grep -qE '^[a-z0-9._=-]+$'; do
        USERNAME="$(ask 'Kies een gebruikersnaam (kleine letters en cijfers): ' | tr 'A-Z' 'a-z')"
    done
    NEW_PASSWORD="${INBOX_PASSWORD:-$(LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 20)}"
    setenv MATRIX_USER "$USERNAME"
fi
ADMIN="@$USERNAME:$SERVER_NAME"

# 5. Configuratie maken (alleen wat nog ontbreekt)
say "Configuratie maken"
docker compose run --rm --no-deps -T -e SERVER_NAME="$SERVER_NAME" --entrypoint python synapse /setup/synapse-setup.py
for b in whatsapp meta signal; do
    docker compose run --rm --no-deps -T -e SERVER_NAME="$SERVER_NAME" -e ADMIN="$ADMIN" --entrypoint sh "$b" /setup/bridge-setup.sh "$b"
done

# 6. Starten
say "Server en bridges starten"
docker compose up -d --remove-orphans --wait synapse || fail "Synapse start niet. Bekijk: docker compose -f '$DIR/docker-compose.yml' logs synapse"
docker compose up -d --remove-orphans

if [ -n "$NEW_PASSWORD" ]; then
    out="$(docker compose exec -T synapse register_new_matrix_user -c /data/homeserver.yaml -u "$USERNAME" -p "$NEW_PASSWORD" -a http://localhost:8008 2>&1)" \
        || { printf '%s\n' "$out"; fail "Account aanmaken mislukt."; }
fi

cat <<DONE

============================================================
 Inbox draait.
============================================================
 Server:          https://$SERVER_NAME
 Gebruikersnaam:  $USERNAME
DONE
[ -n "$NEW_PASSWORD" ] && printf ' Wachtwoord:      %s   <- schrijf dit op, het wordt niet opnieuw getoond\n' "$NEW_PASSWORD"
cat <<DONE

 Eenmalig:
 1. Zet in Tailscale HTTPS aan: https://login.tailscale.com/admin/dns
    -> "HTTPS Certificates" -> Enable.
 2. Installeer op je telefoon Tailscale en log in met hetzelfde account.
 3. Installeer Element (Play Store / App Store). Kies "Andere server",
    vul https://$SERVER_NAME in en log in.
 4. Start een chat met deze bots en stuur "login":
      @whatsappbot:$SERVER_NAME   (scan de QR-code met WhatsApp)
      @metabot:$SERVER_NAME       (kies Instagram of Messenger)
      @signalbot:$SERVER_NAME     (scan de QR-code met Signal)

 Bijwerken: voer hetzelfde installatiecommando opnieuw uit.
============================================================
DONE
