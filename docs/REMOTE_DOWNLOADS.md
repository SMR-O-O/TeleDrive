# Remote Downloads (Torrents, Direct Links & Media)

TeleDrive integrates remote cloud downloading via GitHub Actions (`.github/workflows/remote_download.yml`). Paste any supported link into **Home → Remote downloads**, **Transfers → Cloud download icon**, or **Settings → Advanced → Remote downloads**, choose **Telegram** or **Google Drive** as the destination, and track live step progress right inside the app.

## Supported link types

- **Magnet URIs** (`magnet:?xt=...`) — downloaded via `aria2c` (`--seed-time=0`, `--bt-stop-timeout=300`)
- **`.torrent` URLs** — downloaded via `aria2c` with `--follow-torrent=mem`
- **Direct HTTP/HTTPS/FTP URLs** — downloaded via `aria2c` with 16 parallel connections
- **Media / video links** (YouTube, Twitch, Vimeo, X/Twitter, Instagram, TikTok, Reddit, SoundCloud, etc.) — downloaded via `yt-dlp` + `ffmpeg` (with optional format selector)

In **Auto** mode, the workflow inspects the URL (and HTTP `Content-Type` header for unknown links) and falls back between `yt-dlp` and `aria2c` if the first engine fails on an `http(s)://` link.

## App setup (everything in-app, no hardcoded tokens)

1. Create a **fine-grained Personal Access Token** on GitHub scoped to your repository (`SMR-O-O/TeleDrive`) with:
   - **Actions:** Read and write
   - **Secrets:** Read and write (lets TeleDrive manage runner secrets in-app)
   - **Contents:** Read-only (optional)
2. Open **Remote downloads → Settings icon** in TeleDrive and enter:
   - **Owner:** e.g. `SMR-O-O`
   - **Repository:** e.g. `TeleDrive`
   - **Branch:** `master` (or your feature branch)
   - **Workflow file:** `remote_download.yml`
   - **Personal access token:** your PAT (encrypted on device with TeleDrive's `CredentialCipher` — Android Keystore / Windows DPAPI / local key file)
3. Tap **Save & test** to verify connectivity to the workflow.
4. Scroll down to **Cloud runner secrets** right inside the same screen:
   - For **Telegram**: tap **Sync from TeleDrive** to encrypt and upload `TELEGRAM_CHANNEL_ID`, `TELEGRAM_API_ID`, and `TELEGRAM_API_HASH` directly from your app settings, then paste your `@BotFather` token into `TELEGRAM_BOT_TOKEN` (supports up to 2 GB+ via MTProto — no `TELEGRAM_SESSION` needed).
   - For **Google Drive**: paste either raw `rclone.conf` text (auto-encoded to Base64) or an existing Base64 string into `RCLONE_CONFIG_BASE64`, plus optional `RCLONE_GDRIVE_REMOTE`.
   - Every secret is encrypted on-device with libsodium sealed box (`crypto_box_seal`) before being uploaded to GitHub.

## GitHub Actions repository secrets reference

*(All of these can be added, updated, or deleted directly from **Remote downloads → Settings** in the app, or manually under **Repository → Settings → Secrets and variables → Actions**.)*

### For Google Drive uploads

| Secret | Required | Description |
| --- | --- | --- |
| `RCLONE_CONFIG_BASE64` | Yes | Base64-encoded contents of `~/.config/rclone/rclone.conf` |
| `RCLONE_GDRIVE_REMOTE` | No | Optional remote override (e.g. `mycrypt:`). Defaults to `gdrive-crypt:` when encryption is enabled, or `gdrive:` otherwise. |

### For Telegram channel uploads

| Secret | Required | Description |
| --- | --- | --- |
| `TELEGRAM_CHANNEL_ID` | Yes | Target private channel ID (e.g. `-1001234567890`) or `@username` |
| `TELEGRAM_API_ID` | Recommended | From [my.telegram.org](https://my.telegram.org) — enables MTProto uploads up to ~2 GB (larger files are auto-split into `.part001`, `.part002`, ...) |
| `TELEGRAM_API_HASH` | Recommended | Matching API hash from my.telegram.org |
| `TELEGRAM_SESSION` | Recommended* | Telethon `StringSession` for a user account with permission to post to the channel |
| `TELEGRAM_BOT_TOKEN` | Fallback* | Bot token added as admin to the channel. Used with MTProto when `API_ID`/`API_HASH` are set, or via Bot API (50 MB max per file) if not. |

\*Provide either `TELEGRAM_SESSION` (recommended) or `TELEGRAM_BOT_TOKEN`.

## Security notes

- Never commit a GitHub token to source code. If you previously had a token committed in an older repository (such as `CloudDrive/TorrentApp`), revoke it in GitHub Settings → Developer settings → Tokens.
- All workflow inputs are passed through environment variables (`env:`) instead of inline shell interpolation to prevent command injection from special characters in magnet URIs or filenames.
