#!/usr/bin/env python3
"""Check Shidong services and send transition-only email alerts."""

import json
import os
import shutil
import smtplib
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from email.message import EmailMessage
from pathlib import Path

ENV_FILE = Path("/etc/shidong/api.env")
STATE_FILE = Path("/var/lib/shidong-monitor/state.json")
BACKUP_MARKER = Path("/var/backups/shidong/mysql/.last-success")
COOLDOWN_SECONDS = 6 * 60 * 60
BACKUP_MAX_AGE_SECONDS = 26 * 60 * 60


def load_env(path):
    values = {}
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"'):
            value = value[1:-1]
        values[key.strip()] = value
    return values


def command_ok(args):
    try:
        return subprocess.run(
            args, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            timeout=8, check=False
        ).returncode == 0
    except (OSError, subprocess.SubprocessError):
        return False


def http_status(url):
    try:
        with urllib.request.urlopen(url, timeout=5) as response:
            return response.status
    except urllib.error.HTTPError as error:
        return error.code
    except (OSError, ValueError):
        return 0


def memory_percent_available():
    info = {}
    for line in Path("/proc/meminfo").read_text(encoding="utf-8").splitlines():
        key, value = line.split(":", 1)
        info[key] = int(value.strip().split()[0])
    return info.get("MemAvailable", 0) * 100 / max(info.get("MemTotal", 1), 1)


def cert_expiring_soon():
    candidates = (
        Path("/etc/letsencrypt/live/api.shidongfit.online/fullchain.pem"),
        Path("/etc/nginx/ssl/shidong-fullchain.pem"),
    )
    path = next((candidate for candidate in candidates if candidate.exists()), None)
    if path is None:
        return True
    return not command_ok([
        "openssl", "x509", "-checkend", "2592000", "-noout", "-in", str(path)
    ])


def collect_issues():
    issues = []
    for service in ("shidong-api", "nginx", "mysql"):
        if not command_ok(["/bin/systemctl", "is-active", "--quiet", service]):
            issues.append("service_down:" + service)
    if http_status("http://127.0.0.1:8080/") != 200:
        issues.append("backend_http_not_200")
    if not command_ok(["/usr/bin/mysqladmin", "ping", "--silent"]):
        issues.append("mysql_ping_failed")
    disk_usage = shutil.disk_usage("/")
    if disk_usage.used * 100 / disk_usage.total >= 85:
        issues.append("disk_ge_85pct")
    if memory_percent_available() < 10:
        issues.append("memory_available_lt_10pct")
    if cert_expiring_soon():
        issues.append("tls_cert_missing_or_expiring_30d")
    try:
        backup_age = time.time() - BACKUP_MARKER.stat().st_mtime
    except OSError:
        backup_age = None
    if backup_age is None or backup_age > BACKUP_MAX_AGE_SECONDS:
        issues.append("last_successful_backup_older_than_26h")
    return issues


def send_mail(env, subject, body):
    host = env.get("MAIL_HOST", "").strip()
    port = int(env.get("MAIL_PORT", "465") or "465")
    username = env.get("MAIL_USERNAME", "").strip()
    password = env.get("MAIL_PASSWORD", "")
    sender = env.get("MAIL_FROM", "").strip() or username
    recipient = username if "@" in username else sender
    if not host or not sender or not recipient:
        raise RuntimeError("mail configuration incomplete")

    message = EmailMessage()
    message["From"] = sender
    message["To"] = recipient
    message["Subject"] = subject
    message.set_content(body)
    ssl_enabled = env.get("MAIL_SSL_ENABLED", "true").lower() == "true"
    if ssl_enabled:
        client = smtplib.SMTP_SSL(host, port, timeout=12)
    else:
        client = smtplib.SMTP(host, port, timeout=12)
        client.starttls()
    with client:
        if username and password:
            client.login(username, password)
        client.send_message(message)


def build_body(hostname, kind, issues):
    timestamp = datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")
    lines = [
        f"Shidong monitoring {kind}",
        f"Host: {hostname}",
        f"Time: {timestamp}",
    ]
    if issues:
        lines.append("Issues:")
        lines.extend("- " + issue for issue in issues)
    return "\n".join(lines) + "\n"


def main():
    env = load_env(ENV_FILE)
    hostname = socket.gethostname()

    if "--test-email" in sys.argv:
        send_mail(
            env,
            "[Shidong] monitoring test",
            build_body(hostname, "test successful", []),
        )
        print("test_email_sent=yes")
        return 0

    issues = sorted(collect_issues())
    STATE_FILE.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    try:
        state = json.loads(STATE_FILE.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        state = {}
    previous = state.get("issues", [])
    now = int(time.time())
    sent = False

    if issues and (issues != previous or now - state.get("last_sent_at", 0) >= COOLDOWN_SECONDS):
        send_mail(env, "[Shidong] ALERT " + hostname, build_body(hostname, "ALERT", issues))
        state["last_sent_at"] = now
        sent = True
    elif not issues and previous:
        send_mail(env, "[Shidong] RECOVERED " + hostname, build_body(hostname, "RECOVERED", []))
        state["last_sent_at"] = now
        sent = True

    state.update({
        "hostname": hostname,
        "checked_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "issues": issues,
    })
    temp_state = STATE_FILE.with_suffix(".tmp")
    temp_state.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
    os.chmod(temp_state, 0o600)
    temp_state.replace(STATE_FILE)
    print(
        f"health={'ok' if not issues else 'alert'} issues={','.join(issues) or '-'} "
        f"email_sent={'yes' if sent else 'no'}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
