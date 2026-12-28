# Dot Usage — Android prototype

Unofficial personal Android widget inspired by the existing [clawd-usage-android](https://github.com/OgrryO/clawd-usage-android) fork. It keeps Android's three widget sizes, the original animation scheduler, and layout, while replacing the foreground character with a white, soft six-lobed Dot-inspired mascot and using a graphite palette.

**Status:** prototype. Demo mode is clearly marked and does not show real account values. No autonomous, supported Android quota endpoint has been verified. A private read-only Codex relay is included as the fallback; its mock RPC, parsing and authorization tests pass. A live authenticated account has not been tested.

## Data

The official [Codex app-server protocol](https://github.com/openai/codex/blob/main/codex-rs/app-server/README.md) provides `account/rateLimits/read`. Its [response schema](https://github.com/openai/codex/blob/main/codex-rs/app-server-protocol/schema/json/v2/GetAccountRateLimitsResponse.json) describes used percentage, reset timestamp and window duration. The Android app distinguishes five-hour and weekly windows by their explicit durations (300 and 10080 minutes), not their order. Missing values appear as unavailable, never as 0%. Dot's own separate quota is not available in this interface.

The application has two modes:
- **Demo**: illustrative usage, no account connection.
- **Private relay**: fetches a small JSON snapshot from a user-controlled HTTPS endpoint. It never needs a ChatGPT password, cookie, OAuth access token or API key. The relay uses the official Codex CLI's own login; no credentials are copied to the phone. The HTTPS endpoint requires a separate random relay-only key. A stale snapshot is labeled rather than being presented as fresh.

Weather and service status are disabled by default; enabling weather may send approximate location to the original weather providers.

## Build
Android 12 or later (minSdk 31), JDK 17+, Android SDK 37, Gradle wrapper:
```sh
./gradlew assembleDebug
```
The app ID is `io.github.ogrryo.dotusage`, so it is separate from the original app. Add the desired Dot widget from the launcher's widget picker. Preview in Demo first.

## Private relay (only if needed; not deployed)
Run on your own supported Linux or Windows computer/server with Python 3 and the official Codex CLI installed. Sign in to Codex yourself using its standard login flow. Do not copy tokens or auth files.
```sh
cd relay
python3 -m unittest -v
python3 dot_usage_relay.py --new-key
```
Set the freshly generated key as the environment variable `DOT_USAGE_RELAY_KEY` privately on the host. Run `python3 dot_usage_relay.py`. It binds only to 127.0.0.1:8751. Set up an HTTPS reverse proxy accessible only through a private network/VPN, with a valid TLS certificate, forwarding only `/usage` to that local port. Don't expose the Codex app-server itself. Configure the HTTPS URL and relay-only key in the Android app.

The relay calls only `initialize`, `initialized`, and `account/rateLimits/read`. It does not start inference or read chats or files. It rate-limits reads, rejects unauthenticated callers and sends no account ID/email/token in the response. It returns HTTP 503 rather than manufacturing a zero balance when the upstream read fails.

## Credits and license
Original [clawd-usage-winwidget](https://github.com/Enhed/clawd-usage-winwidget): Venger Sergey. Android port [clawd-usage-android](https://github.com/david-x3d/clawd-usage-android): David. Original copyright and MIT license retained in LICENSE. Dot Usage is unofficial and not affiliated with OpenAI or Anthropic.

## Pace marker
The thin marker uses the original project's separate [pace-tick branch](https://github.com/OgrryO/clawd-usage-android/tree/pace-tick) (commit cbbe84e996b91c0394a25c086475d1872b83d02b). The filled bar is actual used percentage. The marker is the elapsed share of the window (5 hours or 7 days). It is hidden when reset time is missing, expired or outside the expected window. It is a reference for an even pace, not a prediction.

## Compact test APK (0.1.1)
Run `./gradlew assembleRelease` to enable R8 code shrinking and Android resource shrinking. The provided test APK uses a debug signing certificate; future builds intended to update an installed version must use the same signing key, or Android will require uninstall/reinstall. No signing key is included in this repository.
