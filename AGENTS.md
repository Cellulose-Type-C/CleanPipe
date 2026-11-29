# CleanPipe development notes

Keep the working signed-in Studio fallback intact when updating YouTube `WEB_SAFARI` support.
Configure a sibling `CleanPipeExtractor` checkout (or set `newpipe.extractor.dir` in
`local.properties`) when developing extractor changes alongside the app.

Project planning documents:
- `LEGACY_REPLACEMENT_PLAN.md`: phased replacement of legacy playback, XML screens, RxJava,
  downloads, routing, feed workers, and supporting infrastructure. Keep this plan aligned
  with the current source as its phases are implemented.
