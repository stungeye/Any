## Issue 16: A base URL with a bad port says it must start with https:// (Low)

Status: FIXED 2026-12-02. Identified: 2026-12-02. Effort: Small.

- Files: `app/src/main/kotlin/com/stungeye/any/ui/provider/ProviderScreen.kt`, `app/src/main/res/values/strings.xml`, `llm/src/main/kotlin/com/stungeye/llm/Provider.kt`
- Every base URL that cannot be called gives `BASE_URL_NOT_HTTPS`, so the form says "Enter a full address that starts with https://". For `https://example.com:0/v1` or a host OkHttp rejects, the URL already starts with https://, so the hint points the wrong way. Found in the Phase 3 code review.
- Possible direction: a wider message, such as "Enter a full https:// address that can be called", or a new problem for a bad host or port.
- Acceptance: a Robolectric test that a base URL with port 0 shows a message that does not ask for https://.

### Repair

- New problem `BASE_URL_UNUSABLE`, shown as "Check the address for a mistake, such as a bad port or a space". A base URL gets it when it starts with `https://` but a call could not use it: no host, a space, or a port OkHttp rejects.
- `BASE_URL_NOT_HTTPS` is now only for a base URL that does not start with `https://` (any case), such as `http://` or no scheme.
- Which URLs are rejected did not change, only the message.
- Files: `llm/src/main/kotlin/com/stungeye/llm/Provider.kt`, `app/src/main/kotlin/com/stungeye/any/ui/provider/ProviderScreen.kt`, `app/src/main/res/values/strings.xml`, and the tests `ProviderTest`, `ProviderScreenTest`, and `ProviderRouteTest`.
