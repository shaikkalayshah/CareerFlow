"""Create a private, local-only Compose environment. Refuse to replace an existing file."""
import base64
import os
import secrets
from pathlib import Path

path = Path(__file__).resolve().parents[2] / ".env.local"
with os.fdopen(os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600), "w") as out:
    for key in ("PG_ADMIN_PASSWORD", "DB_PASSWORD"):
        print(key + "=" + secrets.token_hex(32), file=out)
    print("CAREERFLOW_MFA_KEY=" + base64.b64encode(secrets.token_bytes(32)).decode(), file=out)
print("Created .env.local for the local database only.")
