# TrueScribe — a stylus-first PDF & EPUB reader for Android

Modeled after Samsung Notes' PDF annotation flow, with the navigation it lacks.

## Mission

TrueScribe is free and open-source software, built on the work of others. This is how we see that.

### Not theft

Everything changed or written here goes back to the public under FOSS licenses, the same way it reached us. TrueScribe is published under the most permissive license its components allow.

### Not plagiarism

Credit belongs to the people whose work this stands on. Every project TrueScribe builds on is listed below with its authors, its license and, where one exists, a way to support it. We take no glory for ourselves.

### Why bother

FOSS has had an ergonomics problem for decades: the code underneath is solid, but the interfaces on top often don't respect the user's time or intelligence. Gardiner Bryant puts it well in [Hammers Without Handles](https://gardinerbryant.com/hammers-without-handles-linux-ux-sucks/). Free software can compete with the best proprietary apps once its interfaces are designed with purpose, instead of resembling the controls of a German WW1 nuclear submarine. TrueScribe is that attempt for reading and annotating documents.

### Credits

| Project | Author(s) | License | Support / donate |
|---|---|---|---|
| [MuPDF](https://mupdf.com) | Artifex Software | AGPL-3.0 | [mupdf.com](https://mupdf.com) (commercial licensing funds its development) |
| [Jetpack Compose & AndroidX](https://developer.android.com/jetpack) | Google and the Android Open Source Project | Apache-2.0 | — |
| [Kotlin](https://kotlinlang.org) & [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | JetBrains and contributors | Apache-2.0 | — |
| [Material Design icons](https://github.com/google/material-design-icons) | Google | Apache-2.0 | — |

TrueScribe's own source code is MIT-licensed. Because the app links MuPDF, a built APK as a whole is distributed under the AGPL-3.0.

## What it does

**Stylus-first input**
- Fingers always navigate: swipe to turn pages, scroll, pinch to zoom, double-tap to zoom, and tap the left or right edge to turn the page.
- The stylus always draws with the selected tool. You never switch between a "read" mode and a "draw" mode.
- Palm rejection: finger touches are ignored while the pen is down or hovering.
- To erase without switching tools, hold the S Pen side button or use the eraser end of the stylus.
- Optional "Draw with finger" (in the ⋮ menu): one finger draws and two fingers navigate.
- Low-latency stylus input (unbuffered dispatch, using every historical touch sample).

**Tools**
- Pressure-sensitive pen.
- Highlighter that blends with multiply, so the text stays crisp underneath.
- Stroke eraser, with "Clear this page".
- **Straight lines**: the pen can draw ruler-straight lines at any angle, and straight highlights always run horizontally along the text line.
- Pen thickness moves in 0.5 pt steps (slider or − / + buttons).
- Hold-to-straighten: pause at the end of any stroke and it snaps into a straight line. Keep moving to adjust it.
- Undo and redo. One eraser swipe counts as one undo step.

**Text marking and notes** (on PDFs with a text layer, including OCR-processed scans, and on ebooks)
- **Text marker** tool: drag the pen across text and it gets marked along the real text lines. Nothing is drawn as ink.
- **Select** tool (I-beam cursor): drag the pen to select text. With a finger, **long-press** a word and drag to extend the selection. Blue handles adjust either end.
- The selection toolbar offers: highlight in one of your three text-marker colours, highlight and add a note, copy, or search the document for the text.
- Tap any mark to change its colour, add or edit a note, copy it or delete it (with Undo).
- **Notes** tab: every annotated passage with its note, in reading order. Each entry has a link back to its exact spot in the document. You can share all notes as Markdown, and the links in the shared text (`truescribe://note/…`) open the app at the passage.

**Toolbar, docked or floating** (switch any time with the Float / dock button, the ⋮ menu or Appearance)
- **Docked:** a ribbon under the top bar. The active tool's three presets sit inline, and settings drop down as a full-width drawer.
- **Floating:** a rail on the lower left or right edge, where the hand holding the tablet rests (tap the grip to switch sides). Presets fan out beside the active tool, and settings open as a bottom sheet.

**Themes**: nine themes with soft gradients and a light scatter of stars. Three are light (Peach Dawn, Mint Breeze, Lilac Cloud), three dark (Midnight Lilac, Deep Sea, Plum Dusk) and three true black for OLED screens (Black Lilac, Black Lagoon, Black Ember).
- The page colour (Auto / White / Black) is set separately from the theme.
- "Follow system dark mode" pairs a day theme with a night theme.

**Page cropping (PDF)**: crop one page, copy the crop to all, odd or even pages, fine-tune any page on its own, then apply everything at once.
- Crop by dragging the frame, with 1 % steppers, or with Fit to content.
- Crops are stored by TrueScribe and can be undone; "Save PDF with annotations" writes them into the copy as the pages' CropBox.

**Presets**: the pen, highlighter and text marker each have three presets that apply to all your documents. Tap a preset dot to use it. Tap it again, or long-press it, to edit its colour and thickness.

**Navigation**: one panel on the left, so the hand that isn't holding the pen can use it
- **Notes**: your marked passages and notes, each with a link back to the text (see above).
- **Contents**: a collapsible outline tree. The current chapter is highlighted and scrolled into view, with Expand all / Collapse buttons.
- **Marks (bookmarks)**: tap the ribbon in the top bar to bookmark a page. Each bookmark is named after its chapter automatically, and you can rename or delete it. Bookmarked pages show a ribbon on the page itself.
- **Search**: full-text search of searchable PDFs and EPUBs as you type. Results are grouped by page, with chapter names and highlighted snippets. A floating "3 of 27 ▲▼" bar lets you step through matches while reading.
- **Pages**: a thumbnail grid you can filter to All, Bookmarked or Annotated pages.
- Page scrubber with the chapter name, volume-key page turning, and a choice of swiping page by page or scrolling continuously.
- Dark pages, and an EPUB text size setting.

**File library (the home screen)**
- Recent, Favorites, Annotated and All files views, plus search, sorting (last opened, date added, title) and a grid or list layout.
- Reading progress shown on each item.
- Star any file to make it a favorite. Long-press a file to rename, share, export or delete it.
- Opens files from other apps through "Open with…" and "Share…".

## Storage design (fast to load)

The original documents are **never rewritten**.

- Imported files are copied into private app storage (`files/books/<id>.pdf|epub`), so they open instantly and keep working if the source app later revokes access.
- Ink and highlights live in the app's own compact binary format: `files/ink/<id>.mink` (see `InkStore` in `data/Ink.kt`). It holds page-space float triples and loads in milliseconds. Files are written atomically.
- Text marks and notes are stored in `files/meta/<id>.notes.json`. EPUB marks are found again by their text after you change the font size.
- Bookmarks and reading position are stored in `files/meta/<id>.json`, as MuPDF location bookmarks, so they survive EPUB re-flow.
- Annotations are merged into a PDF **only when you export**, using ⋮ → *Save PDF with annotations…* or *Share PDF with annotations*. They're written as standard PDF ink annotations, so Acrobat and other readers can see and edit them.

## Building

The project uses Kotlin, Jetpack Compose and MuPDF (`com.artifex.mupdf:fitz:1.28.5`) for rendering, search and outlines. It requires Android 10 (API 29) or later.

**Option A — Android Studio:** Open the folder and press Run. Android Studio downloads Gradle 8.11.1 and the dependencies, including MuPDF from `maven.ghostscript.com`.

**Option B — GitHub Actions (no local setup):** Push the project to a GitHub repository. The included `.github/workflows/build.yml` builds a debug APK on every push. Download it from the run's *Artifacts* section and sideload it.

**Option C — command line:** With the Android SDK installed and `ANDROID_HOME` set, run `./gradlew assembleDebug`. The APK is written to `app/build/outputs/apk/debug/`.

## Notes and limits

- Scanned PDFs can only be searched, selected and text-marked if they contain a text layer. The app does not run OCR itself.
- A text selection stays on one page.
- Text marks aren't part of ink undo/redo. Deleting a mark offers Undo instead.
- EPUB pages re-flow, so EPUB ink is stored separately for each text size: changing the size shows the marks made at that size. Bookmarks follow the text at any size.
- Merging annotations into the file works for PDFs only. Pen pressure is flattened to an average width in the exported PDF.
- **License:** this repository is MIT, but MuPDF is AGPL-3.0, so a built APK as a whole falls under the AGPL. Personal use is fine. If you distribute the app, its source must also be AGPL, unless you buy a commercial MuPDF license from Artifex.

## Code map

```
app/src/main/java/app/margin/reader/
  MainActivity.kt          navigation, "Open with…" intents, volume keys
  pdf/MuDoc.kt             MuPDF wrapper (single render thread): render, outline, search, links, export
  data/Ink.kt              Stroke model + .mink binary format + undo/redo
  data/Library.kt          file library (import, favorites, recents), per-document meta
  data/Export.kt           merge-on-export, share, save-as
  reader/ReaderView.kt     page surface: layout, tiled hi-res zoom, gestures, stylus ink, straight/90° lines
  reader/ReaderController.kt  per-document state: bookmarks, search, autosave
  ui/LibraryScreen.kt      file menu
  ui/ReaderScreen.kt       top bar, tool palette, page scrubber
  ui/ReaderPanel.kt        Contents / Marks / Search / Pages panel
```
