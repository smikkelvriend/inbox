"""Maakt de configuratie van Synapse aan (draait in de Synapse-container). Overschrijft nooit iets dat al bestaat.

Omgeving: SERVER_NAME (bijv. matrix.tail1234.ts.net).
"""
import os
import secrets
import sys

import yaml
from signedjson.key import generate_signing_key, write_signing_keys

BRIDGES = ["whatsapp", "meta", "signal"]
SHARED = "/shared"
DATA = "/data"


def write_once(path, content, mode=0o644):
    if os.path.exists(path):
        return False
    with open(path, "w") as f:
        f.write(content)
    os.chmod(path, mode)
    return True


def main():
    server_name = os.environ.get("SERVER_NAME", "").strip().lower()
    if not server_name:
        sys.exit("SERVER_NAME ontbreekt")
    os.makedirs(f"{SHARED}/registrations", exist_ok=True)

    # Wachtwoord van de database (alleen binnen deze installatie gebruikt).
    write_once(f"{SHARED}/postgres_password", secrets.token_urlsafe(32))
    db_password = open(f"{SHARED}/postgres_password").read().strip()

    # Automatisch "double puppeting": wat je in WhatsApp e.d. zelf stuurt, verschijnt in Matrix als jouw bericht.
    write_once(f"{SHARED}/doublepuppet_token", secrets.token_urlsafe(48))
    dp_token = open(f"{SHARED}/doublepuppet_token").read().strip()
    write_once(f"{SHARED}/doublepuppet.yaml", yaml.safe_dump({
        "id": "doublepuppet",
        "url": None,
        "as_token": dp_token,
        "hs_token": secrets.token_urlsafe(48),
        "sender_localpart": secrets.token_hex(12),
        "rate_limited": False,
        "namespaces": {"users": [{"regex": "@.*:" + server_name.replace(".", "\\."), "exclusive": False}]},
    }, sort_keys=False))

    config_path = f"{DATA}/homeserver.yaml"
    if os.path.exists(config_path):
        existing = yaml.safe_load(open(config_path))
        if existing.get("server_name") != server_name:
            sys.exit(f"Deze installatie hoort bij {existing.get('server_name')}, niet bij {server_name}. "
                     "De servernaam van een Matrix-server kan niet veranderen.")
        print("Synapse is al ingesteld.")
        return

    if not os.path.exists(f"{DATA}/signing.key"):
        with open(f"{DATA}/signing.key", "w") as f:
            write_signing_keys(f, [generate_signing_key("a_" + secrets.token_hex(2))])

    write_once(f"{DATA}/log.config", yaml.safe_dump({
        "version": 1,
        "formatters": {"precise": {"format": "%(asctime)s - %(name)s - %(levelname)s - %(message)s"}},
        "handlers": {"console": {"class": "logging.StreamHandler", "formatter": "precise"}},
        "loggers": {"synapse.storage.SQL": {"level": "WARNING"}},
        "root": {"level": "WARNING", "handlers": ["console"]},
        "disable_existing_loggers": False,
    }))

    config = {
        "server_name": server_name,
        "public_baseurl": f"https://{server_name}/",
        "pid_file": f"{DATA}/homeserver.pid",
        "listeners": [{
            "port": 8008, "type": "http", "tls": False, "x_forwarded": True, "bind_addresses": ["0.0.0.0"],
            # Alleen de client-API: geen federatie met andere servers.
            "resources": [{"names": ["client"], "compress": False}],
        }],
        "database": {"name": "psycopg2", "args": {
            "user": "synapse", "password": db_password, "dbname": "synapse", "host": "postgres", "cp_min": 2, "cp_max": 10,
        }},
        "log_config": f"{DATA}/log.config",
        "media_store_path": f"{DATA}/media_store",
        "signing_key_path": f"{DATA}/signing.key",
        "trusted_key_servers": [],
        "suppress_key_server_warning": True,
        "federation_domain_whitelist": [],
        "allow_public_rooms_over_federation": False,
        "enable_registration": False,
        "registration_shared_secret": secrets.token_urlsafe(48),
        "macaroon_secret_key": secrets.token_urlsafe(48),
        "form_secret": secrets.token_urlsafe(48),
        "report_stats": False,
        "url_preview_enabled": False,
        "presence": {"enabled": False},
        "max_upload_size": "100M",
        "app_service_config_files": [f"{SHARED}/registrations/{b}.yaml" for b in BRIDGES] + [f"{SHARED}/doublepuppet.yaml"],
    }
    with open(config_path, "w") as f:
        f.write("# Gemaakt door Inbox (setup/synapse-setup.py).\n")
        yaml.safe_dump(config, f, sort_keys=False)
    os.chmod(config_path, 0o600)
    os.system(f"chown -R 991:991 {DATA}")
    print(f"Synapse ingesteld voor {server_name}.")


main()
