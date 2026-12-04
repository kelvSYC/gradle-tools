## Release notes
<!--
One bullet per change consumers will notice, tagged with its component (the directory name under cores/):
- [git-core] `GitExport` no longer extracts the archive before it has been downloaded
- [git-core] **Breaking:** `GitExport.target` is now a `DirectoryProperty`
A change that breaks consumers is marked **Breaking:**, needs the release:minor label (release:major from 1.0),
and needs an Upgrading bullet saying what to change:
### Upgrading
- [git-core] Set `target` with `layout.buildDirectory.dir(…)` instead of a `File`
Nothing for consumers to notice? Replace this section's content with: none (optionally ": reason").
-->

## Release

Add the label `release:minor` (while on 0.x) if this PR:

- removes or changes public API (CI enforces this from the `cores/*/api/*.api` dumps)
- raises a core's minimum Gradle tier
- changes plugin or task defaults
- renames a task, extension or plugin ID
- changes only `gradle-extensions`' `src/gradle99` API

From 1.0, a breaking API change needs `release:major` and an API addition needs `release:minor`.

Otherwise, no label.
