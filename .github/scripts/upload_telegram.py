#!/usr/bin/env python3
"""Upload downloaded files from DOWNLOAD_DIR to a Telegram channel.

Supports two modes:
1. MTProto (recommended, via Telethon): requires TELEGRAM_API_ID, TELEGRAM_API_HASH,
   TELEGRAM_CHANNEL_ID, and either TELEGRAM_SESSION (user StringSession) or
   TELEGRAM_BOT_TOKEN. Handles files up to ~2 GB and automatically splits larger files.
2. Bot API fallback: requires TELEGRAM_BOT_TOKEN and TELEGRAM_CHANNEL_ID.
   Limited to 50 MB per file by Telegram's Bot API.
"""

from __future__ import annotations

import asyncio
import json
import mimetypes
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path

BOT_API_MAX_BYTES = 50 * 1024 * 1024
MTPROTO_SPLIT_BYTES = 1900 * 1024 * 1024
CHUNK_READ_BYTES = 8 * 1024 * 1024


def collect_files(download_dir: Path) -> list[Path]:
    files = [
        p for p in sorted(download_dir.rglob("*"))
        if p.is_file() and not p.name.endswith(".aria2") and p.stat().st_size > 0
    ]
    if not files:
        raise SystemExit(f"ERROR: No non-empty files found in {download_dir}")
    return files


def parse_chat_id(raw: str) -> int | str:
    value = raw.strip()
    if value.lstrip("-").isdigit():
        return int(value)
    return value


def split_file(path: Path, part_size: int) -> list[Path]:
    parts: list[Path] = []
    index = 1
    with path.open("rb") as src:
        while True:
            chunk = src.read(min(CHUNK_READ_BYTES, part_size))
            if not chunk:
                break
            part_path = path.with_name(f"{path.name}.part{index:03d}")
            written = 0
            with part_path.open("wb") as dst:
                while chunk:
                    dst.write(chunk)
                    written += len(chunk)
                    remaining = part_size - written
                    if remaining <= 0:
                        break
                    chunk = src.read(min(CHUNK_READ_BYTES, remaining))
            parts.append(part_path)
            index += 1
    return parts


def upload_via_bot_api(bot_token: str, chat_id: int | str, files: list[Path]) -> None:
    endpoint = f"https://api.telegram.org/bot{bot_token}/sendDocument"
    for file_path in files:
        size = file_path.stat().st_size
        if size > BOT_API_MAX_BYTES:
            raise SystemExit(
                f"ERROR: '{file_path.name}' is {size / (1024 * 1024):.1f} MB, which exceeds "
                "the 50 MB Telegram Bot API limit. Configure TELEGRAM_API_ID and "
                "TELEGRAM_API_HASH secrets to upload files up to 2 GB (with auto-splitting)."
            )
        boundary = f"----TeleDriveBoundary{os.urandom(12).hex()}"
        mime_type = mimetypes.guess_type(file_path.name)[0] or "application/octet-stream"
        header_parts = [
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="chat_id"\r\n\r\n'
            f"{chat_id}\r\n".encode("utf-8"),
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="caption"\r\n\r\n'
            f"{file_path.name}\r\n".encode("utf-8"),
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="document"; filename="{file_path.name}"\r\n'
            f"Content-Type: {mime_type}\r\n\r\n".encode("utf-8"),
        ]
        footer = f"\r\n--{boundary}--\r\n".encode("utf-8")
        body = b"".join(header_parts) + file_path.read_bytes() + footer

        req = urllib.request.Request(
            endpoint,
            data=body,
            method="POST",
            headers={"Content-Type": f"multipart/form-data; boundary={boundary}"},
        )
        try:
            with urllib.request.urlopen(req, timeout=300) as resp:
                payload = json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as exc:
            detail = exc.read().decode("utf-8", errors="replace")
            raise SystemExit(f"ERROR: Bot API upload failed (HTTP {exc.code}): {detail}") from exc

        if not payload.get("ok"):
            raise SystemExit(f"ERROR: Bot API upload rejected: {payload}")
        print(f"Uploaded via Bot API: {file_path.name}")


async def upload_via_mtproto(
    api_id: int,
    api_hash: str,
    chat_id: int | str,
    session_str: str,
    bot_token: str,
    files: list[Path],
) -> None:
    from telethon import TelegramClient
    from telethon.sessions import StringSession

    session = StringSession(session_str) if session_str else StringSession()
    client = TelegramClient(session, api_id, api_hash)

    if session_str:
        await client.connect()
        if not await client.is_user_authorized():
            raise SystemExit("ERROR: TELEGRAM_SESSION is invalid or expired.")
    elif bot_token:
        await client.start(bot_token=bot_token)
    else:
        raise SystemExit(
            "ERROR: Configure either TELEGRAM_SESSION or TELEGRAM_BOT_TOKEN alongside "
            "TELEGRAM_API_ID and TELEGRAM_API_HASH."
        )

    try:
        entity = await client.get_entity(chat_id)
        for file_path in files:
            size = file_path.stat().st_size
            if size > MTPROTO_SPLIT_BYTES:
                print(f"Splitting '{file_path.name}' ({size / (1024 * 1024):.1f} MB)...")
                parts = split_file(file_path, MTPROTO_SPLIT_BYTES)
                try:
                    for idx, part in enumerate(parts, start=1):
                        caption = f"{file_path.name} (part {idx}/{len(parts)})"
                        print(f"Uploading {caption}...")
                        await client.send_file(entity, part, caption=caption, force_document=True)
                        print(f"Uploaded: {part.name}")
                finally:
                    for part in parts:
                        part.unlink(missing_ok=True)
            else:
                print(f"Uploading '{file_path.name}' ({size / (1024 * 1024):.1f} MB)...")
                await client.send_file(entity, file_path, caption=file_path.name, force_document=True)
                print(f"Uploaded: {file_path.name}")
    finally:
        await client.disconnect()


def main() -> int:
    download_dir = Path(os.environ.get("DOWNLOAD_DIR", "downloads"))
    channel_raw = os.environ.get("TELEGRAM_CHANNEL_ID", "").strip()
    api_id_raw = os.environ.get("TELEGRAM_API_ID", "").strip()
    api_hash = os.environ.get("TELEGRAM_API_HASH", "").strip()
    session_str = os.environ.get("TELEGRAM_SESSION", "").strip()
    bot_token = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()

    if not channel_raw:
        print("ERROR: Missing repository secret TELEGRAM_CHANNEL_ID.", file=sys.stderr)
        return 1

    chat_id = parse_chat_id(channel_raw)
    files = collect_files(download_dir)

    if api_id_raw and api_hash:
        try:
            api_id = int(api_id_raw)
        except ValueError:
            print("ERROR: TELEGRAM_API_ID must be an integer.", file=sys.stderr)
            return 1
        asyncio.run(upload_via_mtproto(api_id, api_hash, chat_id, session_str, bot_token, files))
    elif bot_token:
        upload_via_bot_api(bot_token, chat_id, files)
    else:
        print(
            "ERROR: Missing Telegram credentials. Set TELEGRAM_CHANNEL_ID plus either "
            "(TELEGRAM_API_ID, TELEGRAM_API_HASH, and TELEGRAM_SESSION or TELEGRAM_BOT_TOKEN) "
            "or TELEGRAM_BOT_TOKEN alone (50 MB max).",
            file=sys.stderr,
        )
        return 1

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
