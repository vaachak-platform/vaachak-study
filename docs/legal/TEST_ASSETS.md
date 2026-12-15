# S06-FINAL-F02 — test asset provenance

**Status: inventory verified; redistribution review pending.** F02.1-R1 records 151 tracked application-resource and test-asset paths in `TEST_ASSET_INVENTORY.tsv`. This is the collector's scoped inventory, not every file in the Git repository.

Three Project Gutenberg reference EPUBs reside under `study/src/androidTest/assets/s024d/` (instrumentation source set, not intended for release packaging). Their OPF metadata reports public domain in the USA; rights in other jurisdictions may differ. The collector recorded Gutenberg terms markers but did not retain the complete license text. Preserve original EPUB bytes and full embedded terms; do not relicense them under MIT. Review [Project Gutenberg redistribution policy](https://www.gutenberg.org/policy/license) and applicable jurisdiction before distribution.

| Fixture | OPF title | SHA-256 |
|---|---|---|
| [pg14474.epub](https://www.gutenberg.org/ebooks/14474) | The Chemical History of a Candle | `9f4ae6b16673aeae71d38a68f4007dbc7cf6cdb32b95b23134adf425e2e16c67` |
| [pg25509.epub](https://www.gutenberg.org/ebooks/25509) | The World's Greatest Books — Volume 15 — Science | `2288492be3b3a6cf2e1174db1af3268f72b9c8a0e4e82f771e69e1fdd7d358a9` |
| [pg52091.epub](https://www.gutenberg.org/ebooks/52091) | An essay on the foundations of geometry | `f4576595e7bba1c38a53d5f12261b9bdaeefe393335d35d91e6696f651c4986b` |

Other fixtures are not automatically presumed original from filename alone. Confirm generation/provenance for remaining PDF, EPUB, image and resource files using existing repository fixture documentation and generators. Preserve third-party terms for any borrowed material; verify production APK excludes androidTest fixtures. No golden, fixture or resource bytes are modified by this licensing candidate.

## F02.3-R1 terms recovery

All three unchanged Gutenberg reference EPUBs have an embedded entry with the full-license heading and sections 1.A and 5 markers. Entry identities and SHA-256 are recorded in the recovered upstream index. Marker checks do not prove complete legal compliance; preserve original terms and review jurisdiction-specific obligations. Production APK exclusion remains mandatory.
