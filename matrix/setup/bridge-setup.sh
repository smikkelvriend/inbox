#!/bin/sh
# Stelt één bridge in (draait in de container van die bridge). Overschrijft geen bestaande configuratie.
# Gebruik: bridge-setup.sh whatsapp|meta|signal   Omgeving: SERVER_NAME, ADMIN (bijv. @floyd:matrix.tail1234.ts.net)
set -eu
BRIDGE="$1"
case "$BRIDGE" in
    whatsapp) BIN=mautrix-whatsapp; PORT=29318 ;;
    meta)     BIN=mautrix-meta;     PORT=29319 ;;
    signal)   BIN=mautrix-signal;   PORT=29328 ;;
    *) echo "onbekende bridge: $BRIDGE"; exit 1 ;;
esac
[ -x "/usr/bin/$BIN" ] || BIN=$(ls /usr/bin/mautrix-* | head -n 1)
: "${SERVER_NAME:?}" "${ADMIN:?}"
DP_TOKEN=$(cat /shared/doublepuppet_token)
export SERVER_NAME ADMIN DP_TOKEN BRIDGE PORT

if [ ! -f /data/config.yaml ]; then
    "$BIN" -c /data/config.yaml -e >/dev/null
    yq -i '
        .homeserver.address = "http://synapse:8008" |
        .homeserver.domain = strenv(SERVER_NAME) |
        .appservice.address = "http://" + strenv(BRIDGE) + ":" + strenv(PORT) |
        .appservice.hostname = "0.0.0.0" |
        .database.type = "sqlite3-fk-wal" |
        .database.uri = "file:/data/bridge.db?_txlock=immediate" |
        .bridge.permissions = {"*": "relay"} |
        .bridge.permissions[strenv(SERVER_NAME)] = "user" |
        .bridge.permissions[strenv(ADMIN)] = "admin" |
        .matrix.federate_rooms = false |
        .double_puppet.servers = {} |
        .double_puppet.secrets = {} |
        .double_puppet.secrets[strenv(SERVER_NAME)] = "as_token:" + strenv(DP_TOKEN) |
        .encryption.allow = true |
        .encryption.default = true |
        .backfill.enabled = true |
        .backfill.max_initial_messages = 2000 |
        .backfill.max_catchup_messages = 1000 |
        .logging.min_level = "info" |
        .logging.writers = [{"type": "stdout", "format": "pretty"}]
    ' /data/config.yaml
    if [ "$BRIDGE" = whatsapp ]; then
        # Bij het koppelen een jaar geschiedenis van je telefoon vragen in plaats van drie maanden.
        yq -i '.network.history_sync.request_full_sync = true' /data/config.yaml
    fi
    if [ "$BRIDGE" = meta ]; then
        yq -i '.appservice.bot.username = "metabot" | .appservice.bot.displayname = "Instagram & Messenger bridge bot"' /data/config.yaml
    fi
    echo "$BRIDGE: configuratie gemaakt."
fi

if [ ! -f /data/registration.yaml ]; then
    "$BIN" -g -c /data/config.yaml -r /data/registration.yaml >/dev/null
    echo "$BRIDGE: registratie gemaakt."
fi
mkdir -p /shared/registrations
cp /data/registration.yaml "/shared/registrations/$BRIDGE.yaml"
chmod 644 "/shared/registrations/$BRIDGE.yaml"
chown -R "${UID:-1337}:${GID:-${UID:-1337}}" /data
