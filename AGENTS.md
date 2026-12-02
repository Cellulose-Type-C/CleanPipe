# CleanPipe development notes

## Platform priority — Android first (mandatory)

Android is the primary platform and the reference implementation. **All iteration, planning,
design, implementation, debugging, and validation MUST target Android first.** Desktop is a port:
it comes only after the Android implementation is designed and debugged. Do not design around the
desktop target, make desktop-first changes, or compromise Android behavior for desktop parity.
Port a working Android change to desktop afterward, preserving the Android behavior.

Keep the working signed-in Studio fallback intact when updating YouTube `WEB_SAFARI` support.
Configure a sibling `CleanPipeExtractor` checkout (or set `newpipe.extractor.dir` in
`local.properties`) when developing extractor changes alongside the app.

Project planning documents:
- `LEGACY_REPLACEMENT_PLAN.md`: phased replacement of legacy playback, XML screens, RxJava,
  downloads, routing, feed workers, and supporting infrastructure. Keep this plan aligned
  with the current source as its phases are implemented.
