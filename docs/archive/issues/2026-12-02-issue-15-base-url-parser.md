## Issue 15: A base URL that every call rejects can be saved (Low)

Status: FIXED 2026-12-02. Identified: 2026-12-02. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/Provider.kt`, `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`
- `problems()` checks the base URL with `java.net.URI`. A call builds it with OkHttp's `toHttpUrlOrNull`. The two disagree:
  - `https://api.openai.com:0/v1` has no problems, so it saves. OkHttp rejects port 0, so `prepare` fails and every Test says "Something went wrong." with no hint that the URL is at fault.
  - `https://my_host.example.com/v1` is rejected with "Enter a full address that starts with https://", because `URI` finds no host when it has an underscore. OkHttp would call it.
- Checked 2026-12-02 by parsing both URLs with `URI` and OkHttp 4.12's `HttpUrl` (5.x parses ports the same way). Not seen in the app.
- Possible direction: check the URL with `toHttpUrlOrNull` too, or reject what OkHttp rejects. Decide whether underscore hosts are worth allowing; `Provider.host` would then need the same parser, or keys could be tied to a host the call does not use.
- Acceptance: a JVM test that a base URL with port 0 has a problem, and a recorded decision on underscore hosts.

### Repair

- OkHttp, which makes the calls, decides whether a base URL can be called and what its host is. `URI` still checks the text first, because OkHttp alone reads `https:///v1` as host `v1` and accepts spaces and backslashes.
- Port 0 now says "not HTTPS", so it is not saved. A host with an underscore is allowed.
- A key is tied to OkHttp's host. It is the same as before for every host `URI` read, except IPv6: a saved provider with an IPv6 base URL loses its key once and asks for it again.
- A call's URL is built in one place, `Provider.callUrl`, so `HttpLlmClient` no longer parses the base URL itself.
- `FakeLlm` in `:app` keeps `URI` for the host, since `:app` has no OkHttp. The test URLs give the same host either way. `URI` reads no host for an underscore host, so in the fake two such hosts count as the same and the key is kept. No test uses one.
- OkHttp also reads some hosts that `URI` rejected, so they now save: percent-encoded or non-ASCII hosts, such as `https://%65xample.com/v1` (host `example.com`). The key still goes only to the host the call goes to. An IPv6 address with a zone ID, such as `https://[fe80::1%25eth0]/v1`, is now rejected; its calls already failed.
- Files: `llm/src/main/kotlin/com/stungeye/llm/Provider.kt`, `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`, `docs/spec/llm.md`, `docs/technical-details.md`, and the test `ProviderTest`. The two changes in `HttpLlmClient.kt` are in the tidy commit before the fix.
