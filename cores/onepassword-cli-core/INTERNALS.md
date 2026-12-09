# Internals

Maintainer notes for `onepassword-cli-core`: the plumbing and the reasons behind it. For usage see
[README.md](README.md).

## Components

- `OnePasswordExtension` registers the build service and hands out value sources.
- `OnePasswordService` is the build service. Every `op` call goes through its `@Synchronized` methods, so one `op`
  process runs at a time and the batch never runs twice. Results live in memory only.
- `OpRunner` (`ExecOpRunner`) starts `op` through `ExecOperations`; tests substitute it (`createRunner()`).
- `InjectBatch` builds the `op inject` template and parses its output. `ItemJson` parses `op item get` output.

## Service identity

One service is registered per distinct connection: the name is `onePassword-` plus the first 12 hex digits of the
SHA-256 of `opCommand`, `account` and `tokenRef`. Each part is length-prefixed (`len:value`, `-` for unset) so unset,
empty and `|`-containing values stay distinct. `opCommand` joins the identity only when set explicitly; its
`which op` default is a service-parameter convention.

The identity is derived at configuration, so its inputs must be known then. A `tokenRef` is described as
`env:NAME` or `sys:NAME`, which never reads the token. A `CredentialReference.Literal` holds the token itself, so it
cannot be described without resolving (or hashing) the token during configuration; it is rejected.

## Batch and fallback flow

1. The first `secret()` request runs `op inject` with every reference of `Params.references`, template on stdin.
2. Values land in the service's map; later requests are answered from it.
3. A reference not in the map is resolved with `op item get <item> --vault <vault> --format json`; the whole item is
   cached by item reference, so later references to the item cost nothing. `item()` shares that cache.
   `?attribute=type` returns the JSON `type` lowercased, to match `op inject` (see spike finding 6). A field whose
   `value` or `totp` is present but not a string fails the item (naming the field ID), rather than reading as `""`.
4. If `op inject` or an `op item get` exits non-zero, `op whoami` runs (0 reads; exit 0 with a valid token, 9 with an
   invalid one) unless it already passed for this service, so it runs at most once while the connection is good. A
   failing `whoami` is a connection failure: the failure that triggered it (the batch's or the item's) is kept,
   carries the `whoami` error as suppressed, and every request fails with it without running `op` again. This keeps
   an unanswered desktop prompt, an invalid token or a lockout from costing one `op` call (and one 60 s timeout) per
   item. Otherwise one reference is bad: after a failed batch, the batch is marked done with no values and each
   reference falls back to its item, so errors attach to the failing reference. A failing item is cached as a
   failure.
5. Failing to create the runner or start `op` (not installed, token variable unset) is also a connection failure.

### Late references

`registerService()` adds references to the registered service's parameters. Gradle isolates a copy of the build
service parameters when it first instantiates the service, so a reference added after that point is not seen by the
running service and takes the item path of step 3. A provider read during configuration instantiates the service
early and causes this. With the configuration cache on, such a read fails the build instead (Gradle cannot store a
build service used at configuration time), so no entry is stored; without it, the value is computed at configuration
and later references are only slower.

## Inject template

```
<M>:<i>:BEGIN
{{ op://vault/item/field }}
<M>:<i>:END
```

`M` is a random UUID per batch and `i` the reference's index. The value is the text between `<M>:<i>:BEGIN\n` and
`\n<M>:<i>:END`, so multi-line values, empty values and values containing `{{ op://... }}` or delimiter-like text
round trip exactly. Never pass `--strict`, and never treat stderr as failure: only the exit code decides.

## Spike findings (`op` 2.43.0, service account, 2026-12-08)

1. `op inject` recovers every value byte-exact in that format: multi-line values, a value containing a literal
   `{{ op://... }}` (not expanded), a value equal to `@@OP-0@@`, non-ASCII text and empty fields. Values agree with
   `op read` minus its single trailing newline.
2. A multi-line value makes `op inject` print a warning on stderr (`the value of "op://..." contains characters
   that could change the structure of the output`) and still exit 0.
3. One unresolvable reference fails the whole `op inject` (exit 1, no stdout), hence the fallback.
4. `op item get --format json` includes concealed values without `--reveal`. Fields have `id`, `type`, `label`, an
   optional `purpose`, an optional `value` (absent when empty, treated as `""`), an optional `section` (`id` and
   optional `label`; a section with no label is named by its `id`) and `reference`. Top level: `id`, `title`,
   `category`, `vault` (`id`, `name`), `sections`.
5. `op whoami` costs no reads.
6. `?attribute=type` through `op inject` returns the type in lowercase (`concealed`, `string`), while the item JSON's
   `type` is uppercase (`CONCEALED`, `STRING`). References with spaces inside `{{ }}` (`op://v/i/Admin Console/f`)
   resolve through `op inject`.
