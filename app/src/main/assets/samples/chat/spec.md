# Chat

A conversation with a model. Its replies come in as it writes them.

## Data
- `localStorage.messages`: a JSON list of the conversation, `{ role, text }`, where role is `user` or `assistant`.

## Behaviour
- Send asks `any.llm` with a short system prompt and the whole conversation, and streams the reply into a bubble with `onText`.
- A message is saved only once its reply is done. If the call fails, both bubbles go, the words go back in the box, and a plain message says why (by the error's `code`).
- New clears the conversation. A reply that ends after New is dropped.
- Send is off while a reply is coming.
