# Vaachak Study v1.0.0 — user guide

## Install and start

Use the GitHub release's direct signed APK and accompanying checksums and notices; verify the APK hash (`shasum -a 256 VaachakStudy-v1.0.0-release.apk` on macOS). Android 11+ is required. Use a fresh installation; old development schemas v1–v6 are unsupported. Never erase an older installation to force an upgrade if it contains valuable data. No account or Internet connection is required. Bring your own books and papers; test documents are not shipped as a sample library.

## Everyday study

1. In **Today**, enter a personal study goal and save it. Use the header profile control to create or switch local profiles. Profiles organize content, not PIN protection or OS-level identity.
2. In **Library**, choose **Import**, then **Choose file** to select a PDF or EPUB using Android's document picker. Study keeps an app-private copy and preserves the original. Search by title/author/filename, filter format, use workspaces and edit local metadata. Select a document to open or resume it. Missing copies may be relinked only to matching original content.
3. PDF offers page controls, fit/zoom, bookmarks and focus; PDF text extraction/search requires API 35+. EPUB offers chapter navigation, supported contents, search, bookmarks, display and resume. Exact raster text selection and advanced crop/continuous PDF are not available. Links reference original editions, not merely filenames.
4. In **Notes**, choose **Open notes**, create a notebook, then **New note** or **New handwritten note**. Save before leaving; lock notes when finished. Reader-linked notes and ink use supported page/approximate EPUB locations. Explicit exports are readable outside the app. Deletion is logical, not forensic erasure.
5. In **Practice**, choose **Open private learning**, create decks/cards or questions, review due cards, use practice or examinations and inspect attempt history. Questions support the implemented objective formats; imported JSON is previewed before acceptance. No automatic open-ended grading.
6. In **Tutor**, choose **Open private Tutor** and author your curriculum and lessons. Use Diagnostic, Evidence and Planner to manage learning. Generate a preview for 5–180 minutes and explicitly accept eligible tasks; a preview alone saves nothing. See the [detailed Tutor guide](S05_TUTOR_USER_GUIDE.md).
7. In **Settings → Appearance**, select System, Light, Dark or E Ink. Wide layouts use a navigation rail; compact layouts use bottom navigation. E Ink mode is monochrome appearance, not a guarantee of physical refresh or stylus behavior.

## Keep your data safe

Imported files are app-private but not independently encrypted by the app; sensitive Notes and learning records use local Keystore-backed encryption. Key loss or uninstall may prevent recovery. Keep original documents separately and use explicit exports where available. No cloud backup, sync or connected AI in this version. Do not treat profiles as independent password-protected vaults. Protected screens have selective capture/overlay controls, not universal protection. See [security policy](../../SECURITY.md), [device support](DEVICE_SUPPORT.md) and [release qualification](../RELEASE_V1.0.0.md).
