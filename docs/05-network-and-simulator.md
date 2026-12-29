# 5. Network inspector and simulator

## Network inspector

Open it from **Loupe › Network**, the *Network* row on the home screen, or the *Network* button in the notification.

### Request list

Each row shows:
- A coloured **status**: green 2xx, blue 3xx, orange 4xx, red 5xx, `ERR` when there was no response (timeout, unknown host, offline), and `…` while still running.
- Method, path, host, time, duration (orange when over 1 second), and size.
- The error message for requests that failed completely.
- A `SIM` label when the response came from the simulator or a mock.

**Search** covers the URL, method, status (`404`) and body contents (3 characters minimum).

**Filters**: All, Failed, 4xx, 5xx, No response, Slow > 1 s, Mocked.

**Toolbar actions**: share everything currently shown as **HAR** (opens in Chrome DevTools, Charles or Proxyman) and clear everything.

### Request detail

Three tabs:
- **Overview**, in five groups:
  - **Request**: URL, method, host, host IP and protocol (h2/http1.1).
  - **Result**: status, error, mock or simulation, content type.
  - **Security**: SSL yes/no, TLS version and cipher suite.
  - **Timing**: request time, response time and duration.
  - **Size**: request, response and total size.

  Host IP comes from the connection when `LoupeInterceptor` is added with `addNetworkInterceptor`. As an application interceptor (the default) Loupe looks the host up in the background after the response arrives, so the IP can appear a moment later.
- **Request**: headers and body.
- **Response**: headers and body. Images are shown as images, and gzip is decompressed automatically.

How headers and bodies are shown:
- Headers are listed one per line as `name: value`, with the name coloured. Lists of more than 4 headers start collapsed: tap **Show** to open them. Tap a header to copy its value. **Copy** next to the section title copies all headers as `Name: value` lines.
- JSON bodies are pretty-printed and coloured: keys, strings, numbers and `true`/`false`/`null` each get their own colour. Form bodies (`a=1&b=2`) colour keys and values. Bodies over 30,000 characters are shown without colours so the screen stays smooth.
- Bodies show line numbers and keep long lines on one line, so the structure stays intact (scroll sideways). **Wrap** wraps long lines instead.
- **Copy** next to the body copies the pretty-printed body. You can also long-press the body to select part of it.
- Copied text is the redacted copy, so secrets stay `•••`.

The ⋮ menu:

| Action | Result |
|---|---|
| Copy URL | The full URL to the clipboard |
| Copy as cURL | A ready-to-run `curl` command (sensitive headers stay redacted) |
| Copy everything | Request and response as text |
| Copy request body | The request body only, pretty-printed |
| Copy response body | The response body only, pretty-printed |
| **Mock this response…** | Opens the mock editor pre-filled with this request's method, path, status, content type and body |

The share icon shares this request as text.

### What Loupe never changes

The app **always** receives the real response. Loupe only reads a copy of the body through `peekBody`, up to `maxBodyBytes`. Redaction only applies to the copy Loupe stores.

Bodies that are not read:
- *One-shot* or *duplex* request bodies: recorded as `(streaming body not captured)`.
- Server-sent events (`text/event-stream`): recorded as `(event stream not captured)`, because reading a copy would hold the stream back from the app.
- Binary bodies other than images: recorded as `(binary body, <size>)`.

## Network simulator

Open it from **Loupe › Network simulator**. While any setting is active:
- the bubble turns **orange**,
- a "Network simulator is on" banner appears on the Loupe home screen,
- the settings **survive a restart**, which is useful for testing cold starts while offline.

Go back to the real network with **Turn all off** (simulator screen) or **Turn off** (banner). This clears offline, delay and failures and **disables** your mocks without deleting them: switch a mock back on from the list when you need it again. Delete a mock from its editor (trash icon).

### Connection

| Setting | Effect on the app |
|---|---|
| **Offline mode** | Every request fails immediately with `UnknownHostException`, exactly like airplane mode. Nothing is sent to the server. |
| **Extra delay** (0–15 s) | Every request is held before it's sent. Good for testing loading states, skeletons, timeouts and double taps. |
| **Random failures** (0–100%) | The percentage of requests that fail with `IOException`. Good for testing retries and error messages. |

**Presets**: Offline, Slow network (+3 s), Flaky (30% fail + 800 ms), Timeout (+15 s).

### Mock responses

A mock replaces the response for matching requests, **without touching the backend**.

| Field | Notes |
|---|---|
| Name | Any label (shown in request detail as "Mocked by") |
| Method | `ANY` or `GET`/`POST`/`PUT`/`PATCH`/`DELETE` |
| URL contains | Part of the URL, for example `/v1/profile`. Empty means **every** request. |
| Status code | 100–599 (quick chips: 200, 201, 204, 400, 401, 403, 404, 409, 422, 429, 500, 502, 503) |
| Delay | Wait before the mock response is returned |
| Content-Type | Defaults to `application/json` |
| Response body | Any text |

Matching rule: the **first enabled** mock that matches (in list order) wins. Each mock can be switched on and off.

The fastest way to create a mock: open the real request in Network, choose **⋮ › Mock this response…**, change the status or body, then **Save and enable**.

### Common scenarios

| Scenario | How |
|---|---|
| Session expired | Mock `ANY /` with 401, or an "Expire token" action in the developer panel |
| Server maintenance | Mock 503 with a maintenance body |
| Empty list | Mock 200 with `{"items":[]}` |
| Validation error | Mock 422 with the backend's error body |
| Rate limit | Mock 429 |
| Slow network on one screen | Mock 200 with the real body and a 5000 ms delay |
| Offline cold start | Turn on Offline, then close and reopen the app |

### For developers: how mocks work

`LoupeInterceptor` is an application interceptor. For a matching request it does **not** call `chain.proceed`; it builds its own `Response` (protocol HTTP/1.1, with an `X-Loupe-Mock` header). Interceptors added before Loupe still run; interceptors after it (and network interceptors) are skipped for that request.
