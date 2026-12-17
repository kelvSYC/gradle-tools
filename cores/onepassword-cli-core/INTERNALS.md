# Internals

Maintainer notes for `onepassword-cli-core`: the plumbing and the reasons behind it. For usage see
[README.md](README.md).

## Components

- `OnePasswordExtension` registers the build service and hands out value sources.
- `OnePasswordService` is the build service. Its `@Synchronized` methods keep the batch from running twice and
  guard its caches; results live in memory only. Every `op` process of every service loaded by the same classloader
  runs under one shared lock (see Shared `op` lock).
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

### Several accounts

Several accounts work passively but are neither documented nor tested. Unlike cloud credentials, where several per
build are normal, 1Password's model is one account holding every secret, so the plugin offers one connection per
project and the README does not advertise more. A connection with a different `account` or `tokenRef` is simply
another service, with its own batch, caches and token; a project needing a second one can create another
`OnePasswordExtension` (`extensions.create(name, OnePasswordExtension::class.java, gradle.sharedServices)`). Known
gaps: a connection without `tokenRef` inherits any `OP_SERVICE_ACCOUNT_TOKEN` in the build's environment, which `op`
is expected to use in preference to the desktop-app account named by `account`, so mixing the two needs `tokenRef`;
whether each desktop-app account needs its own approval prompt is unknown; the shared `op` lock serializes calls
across accounts.

## Batch and fallback flow

1. The first `secret()` request runs `op inject` with every reference of `Params.references` but one-time
   passwords, template on stdin.
2. Values land in the service's map; later requests are answered from it.
3. A reference not in the map is resolved with `op item get <item> --vault <vault> --format json`; the whole item is
   cached by item reference, so later references to the item cost nothing. `item()` shares that cache. A field
   whose `value` or `totp` is present but not a string fails the item (naming the field ID), rather than reading as
   `""`. Two kinds of reference never take this path (see Attribute references).
4. If `op inject` or an `op item get` exits non-zero, `op whoami` runs (0 reads; exit 0 with a valid token, 9 with an
   invalid one) unless it already passed for this service, so it runs at most once while the connection is good. A
   failing `whoami` is a connection failure: the failure that triggered it (the batch's or the item's) is kept,
   carries the `whoami` error as suppressed, and every request fails with it without running `op` again. This keeps
   an unanswered desktop prompt, an invalid token or a lockout from costing one `op` call (and one 60 s timeout) per
   item. Otherwise one reference is bad: after a failed batch, the batch is marked done with no values and each
   reference falls back to its item, so errors attach to the failing reference. A failing item is cached as a
   failure. An `op` answer that the item or field does not exist (`OpResult.isNotFound`, matched on the phrases `op`
   2.x writes: "isn't an item", "could not find item", "could not find field or file", "isn't a field in the"; never
   when stderr says "isn't a vault") is not a failure: it skips the connection check and gives `null`, cached like an
   item.
5. Failing to create the runner or start `op` (not installed, token variable unset) is also a connection failure.

### Attribute references

- `?attribute=otp` is never put in the batch and never cached: every request runs `op read <reference>`. The code
  rotates every 30 s, so a value batched at the first request would have expired for a task that reads it later in a
  long build. Gradle computes a value-source provider once, so a reused provider still returns its first code; the
  README tells users to create one provider per use. A failing read checks the connection like any other call; a failure that is not a connection failure
  is not cached either, so the next request runs `op read` again.
- `?attribute=type` outside the batch (a late reference, or after a failed batch) runs `op read <reference>`, cached
  like a value (a failure is cached too). The item JSON cannot answer it: `op` maps the JSON `type` to the attribute
  value in a way that is not a plain lowercase (see spike finding 7), and only a few types have been observed.
- `op read` appends one newline to the value; exactly one trailing `\n` is removed.

### Shared `op` lock

Every `op` process runs while holding `opLock`, a `ReentrantLock` in `OnePasswordService.kt`. Several services
(connections) calling `op` at once on a fresh daemon made the desktop app raise one approval prompt per concurrent
call; behind the lock the later calls queue until the first is answered, then reuse the approval. When the first
call times out (60 s, `authorization timeout`), the queued ones are expected to fail quickly (an `op whoami` right
after fails in about 0.1 s). Caches stay per service.

The lock is a static of the plugin's classes, so it is shared only by the services whose classes one classloader
loaded. Gradle gives a plugin applied in several projects one classloader when it is declared once in a common parent
(the README recommends `apply false` in the root build script). Gradle also reuses a classloader for an identical
plugin classpath, so included builds using the same plugin version share the lock: six included builds, from an
`includeBuild` of the core and from a published version alike, loaded one classloader, ran their six `op inject`
calls one after another and, with the desktop app on a fresh daemon, showed one prompt. A plugin resolved at
different versions gets separate copies and separate locks. A lock outside the classloader (for example in system
properties) was rejected; the README documents the scope instead.

Services, unlike the lock, are per build: each build of a composite has its own `BuildServiceRegistry`, so each
included build that reads secrets runs its own batch. A service shared across a composite would need process-wide
state, the same trade-off rejected for the lock.

The lock is taken with `lockInterruptibly()`, so a cancelled build does not wait out another service's 60 s prompt.
An interrupted wait restores the thread's interrupt flag and throws `OnePasswordException` with the
`InterruptedException` as cause. It is not a connection failure and is never cached; an interrupted batch is left to
run on the next request.

A thread takes its service's monitor (`@Synchronized`) before the shared lock, and the shared lock is held only
around `OpRunner.run`, which never calls back into a service, so the two locks are always taken in the same order and
cannot deadlock.

### Failure messages

A message that names references (`op` failures, a malformed `op inject` output) lists at most the first five, then
`… and N more` (`describeReferences`), so a failed batch of many references stays readable.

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
6. References with spaces inside `{{ }}` (`op://v/i/Admin Console/f`) resolve through `op inject`.
7. `?attribute=type` through `op` maps the item JSON's `type` as follows: `CONCEALED` to `concealed`, `STRING` to
   `string`, `MENU` to `menu`, `DATE` to `date`, but `OTP` to `OTP`. Other types are unmeasured.
8. `?attribute=otp` returns the current 6-digit TOTP code, which rotates every 30 s.
9. With the desktop app, two services calling `op` concurrently on a fresh daemon each raised their own approval
   prompt. With 1Password locked and the prompt unanswered, `op` fails after 60 s with `authorization timeout`, and an
   `op whoami` immediately after fails in about 0.1 s.
