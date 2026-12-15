"""Run the packaged application with test mail on the developer's machine only."""
import os
import subprocess
import tempfile
from pathlib import Path

root = Path(__file__).resolve().parents[2]
values = dict(line.split("=", 1) for line in (root / ".env.local").read_text().splitlines() if line)
environment = {key: os.environ[key] for key in ("PATH","JAVA_HOME","HOME","USERPROFILE","SYSTEMROOT","TEMP","TMP") if key in os.environ}
environment.update(JDBC_URL="jdbc:postgresql://127.0.0.1:55432/careerflow", DB_USER="careerflow_app",
                   DB_PASSWORD=values["DB_PASSWORD"], CAREERFLOW_MFA_KEY=values["CAREERFLOW_MFA_KEY"],
                   JOBICY_ENABLED="false", JOBS_DEMO="false", PORT="18081")
with tempfile.TemporaryDirectory() as tmp:
    jar = Path(tmp) / "careerflow.jar"
    subprocess.run(["docker","compose","--env-file",".env.local","cp","app:/app/careerflow.jar",str(jar)], cwd=root, check=True)
    subprocess.run(["java","-jar",str(jar),"--spring.profiles.active=local","--server.address=127.0.0.1",
                    "--server.servlet.session.cookie.secure=false"],cwd=tmp,env=environment,check=True)
