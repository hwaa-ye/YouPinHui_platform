#!/usr/bin/env python3
import argparse
import csv
import secrets
import string
import subprocess
import sys
import uuid
from pathlib import Path


LOGIN_USER_TTL_MINUTES = 36000


def run_command(command: list[str]) -> str:
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.strip() or result.stdout.strip() or "命令执行失败")
    return result.stdout


def mysql_exec(container_name: str, sql: str) -> str:
    return run_command(
        [
            "docker",
            "exec",
            "-i",
            container_name,
            "mysql",
            "-N",
            "-B",
            "-uroot",
            "-p123",
            "hmdp",
            "-e",
            sql,
        ]
    )


def redis_exec(container_name: str, *args: str) -> str:
    return run_command(["docker", "exec", "-i", container_name, "redis-cli", *args])


def random_nick() -> str:
    alphabet = string.ascii_lowercase + string.digits
    return "user_" + "".join(secrets.choice(alphabet) for _ in range(10))


def sql_quote(value: str) -> str:
    return "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'"


def ensure_users(mysql_container: str, phones: list[str]) -> dict[str, tuple[str, str, str]]:
    values = ",".join(
        f"({sql_quote(phone)}, '', {sql_quote(random_nick())}, '')"
        for phone in phones
    )
    mysql_exec(
        mysql_container,
        "INSERT IGNORE INTO tb_user (phone, password, nick_name, icon) VALUES " + values + ";",
    )
    phone_list = ",".join(sql_quote(phone) for phone in phones)
    rows = mysql_exec(
        mysql_container,
        f"SELECT id, phone, nick_name, IFNULL(icon, '') FROM tb_user WHERE phone IN ({phone_list}) ORDER BY phone;",
    )
    users: dict[str, tuple[str, str, str]] = {}
    for line in rows.splitlines():
        if not line.strip():
            continue
        user_id, phone, nick_name, icon = line.split("\t")
        users[phone] = (user_id, nick_name, icon)
    return users


def write_token(redis_container: str, token: str, user_id: str, nick_name: str, icon: str) -> None:
    key = f"login:token:{token}"
    redis_exec(
        redis_container,
        "HSET",
        key,
        "id",
        user_id,
        "nickName",
        nick_name,
        "icon",
        icon,
    )
    redis_exec(redis_container, "EXPIRE", key, str(LOGIN_USER_TTL_MINUTES * 60))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=500)
    parser.add_argument("--start-phone", type=int, default=13900000000)
    parser.add_argument("--mysql-container", default="hmdp-mysql")
    parser.add_argument("--redis-container", default="hmdp-redis")
    parser.add_argument("--output", default="benchmark/tokens.csv")
    parser.add_argument("--detail-output", default="benchmark/tokens-detail.csv")
    args = parser.parse_args()

    output_path = Path(args.output)
    detail_output_path = Path(args.detail_output)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    detail_output_path.parent.mkdir(parents=True, exist_ok=True)

    with output_path.open("w", newline="", encoding="utf-8") as token_file, detail_output_path.open(
        "w", newline="", encoding="utf-8"
    ) as detail_file:
        token_writer = csv.writer(token_file)
        detail_writer = csv.writer(detail_file)
        token_writer.writerow(["token"])
        detail_writer.writerow(["phone", "token", "userId"])
        phones = [str(args.start_phone + offset) for offset in range(args.count)]
        users = ensure_users(args.mysql_container, phones)
        for offset, phone in enumerate(phones):
            if phone not in users:
                raise RuntimeError(f"未查询到用户，phone={phone}")
            user_id, nick_name, icon = users[phone]
            token = uuid.uuid4().hex
            write_token(args.redis_container, token, user_id, nick_name, icon)
            token_writer.writerow([token])
            detail_writer.writerow([phone, token, user_id])
            if (offset + 1) % 50 == 0 or offset + 1 == args.count:
                print(f"generated {offset + 1}/{args.count}", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
