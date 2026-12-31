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
| [Phosphor Icons](https://phosphoricons.com) | Helena Zhang, Tobias Fried and contributors | MIT | [phosphoricons.com](https://phosphoricons.com) |

TrueScribe's own source code is MIT-licensed. Because the app links MuPDF, a built APK as a whole is distributed under the AGPL-3.0.

## What it does

**Stylus-first input**
- Fingers always navigate: swipe to turn pages, scroll, pinch to zoom, double-tap to zoom, and tap the left or right edge to turn the page.
- The stylus always draws with the selected tool. You never switch between a "read" mode and a "draw" mode.
- Palm rejection: finger touches are ignored while the pen is down or hovering.
- To erase without switching tools, hold the S Pen side button or use the eraser end of the stylus.
- **Tool wheel at the pen tip** (⋮ → *Pen button opens tool wheel*): the side button opens a round menu right where the pen is. Tools sit on the outer ring and the active tool's presets in the middle, so the toolbar can stay out of the way. The eraser end still erases.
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
- **Notes come from selected text**: select a passage with the Select tool (or long-press with a finger), then pick a note category in the selection capsule to mark it, or tap Note to mark it and write a note. Marks follow the real text lines; nothing is drawn as ink.
- **Select** tool (I-beam cursor): drag the pen to select text. With a finger, **long-press** a word and drag to extend the selection. Blue handles adjust either end.
- A dark **selection capsule** sits above any selection: every note category you have (the last one used is ringed), then Note (in that category), Copy, Search (in this file), Define (dictionary or web definition) and Link (marks the passage and copies a `truescribe://` link to it).
- The **note editor opens right under its passage** (or above it, when the keyboard needs the room) instead of in a dialog. Tapping outside saves.
- **Note badges in the margin**: every passage with a note gets a small badge in its highlight colour beside the page. Tap it to read the note without leaving the page. Can be turned off in the ⋮ menu.
- **Note categories you name yourself**: each category is a highlight colour with your name for it ("Exam", "Look up later", "Quote"…). Add, rename, recolour and delete them from the notes view (*Edit categories…*) or a mark's popup, where you can also move a mark to another category.
- Tap any mark to change its colour, add or edit a note, copy it or delete it (with Undo).
- **Notes** (bottom bar): a full view of every saved passage under the heading of its chapter, with its category, page and note. Filter by category, search, edit or delete; tap a passage to go to its place on the page. Links in exported notes (`truescribe://note/…`) open the app at the passage.
- **Notes dock** (⋮ → *Notes dock*, or the notes button in a mark's popup): a sheet over the bottom of the page, so the page keeps its full size. **Half** shows this page's notes as a row of cards; **Tall** shows every note with category filters and export as **Markdown, CSV or an Anki import file** (passage on the front, note on the back, tags from the category names). Drag or tap the grip to switch, drag down from Half or tap × to close it completely. Tap a note and the page jumps to its passage, placed above the dock.
- **Quotations for papers**: every passage you save, with or without a note, can be quoted. ⋮ → *Source and page numbers* takes the source's details (MLA 9, APA 7 or Chicago; a pasted citation, BibTeX or RIS is read into the fields) and the printed page the PDF starts at, also for scans with two book pages side by side or numbers that jump. You enter the source once per file, and every passage then carries its own citation, also in the notes exports.
- **Export notes** (⋮) from one or more files as a `.quotes` file for CleanOffice, where they can be sorted by source or by category, or as plain text or Markdown.

**Writing tools at the top, left or right** (⋮ → *Writing tools*)
- One ribbon holds pen, highlighter, eraser and text selection, the current tool's three colours and its thickness, undo and redo. Narrow screens show one colour, and redo moves into the ⋮ menu. Tap the active tool, its colour or the thickness for the full settings.
- The caret **folds the ribbon away**. A small grey handle stays at that edge: tap it or pull it to bring the tools back. The page always fits into the space that is left.
- **Bottom bar**: *Page*, *Contents* and *Notes*. It folds away the same way, and Android's own bar keeps a separate strip below it.
- **Tapping the page** hides everything, handles included; tapping again brings it back. While you are zoomed in, the text stays exactly where it is.
- **Tool settings** open as a card: the three preset slots, the pen and highlighter drawn in their current colours (tap one to switch), **thickness** and **opacity** sliders with − / + and the value in the thumb, the straight-line switch, and **strong colours** on two pages plus a **custom colour** picker. Pastel colours from older versions are swapped for their strong twins.

**Display** (⋮ → *Display*): one plain light and one plain dark look, made for reading.
- The **page is white by default, also in dark mode**. Cream and black pages are a choice of their own.
- The app around the page follows Android's setting, or stays light or dark.
- Text size for EPUBs.

**Page cropping (PDF)**: crop one page, copy the crop to all, odd or even pages, fine-tune any page on its own, then apply everything at once.
- Crop by dragging the frame, with 1 % steppers, or with Fit to content.
- Crops are stored by TrueScribe and can be undone; "Save PDF with annotations" writes them into the copy as the pages' CropBox.

**Presets**: the pen and highlighter each have three presets that apply to all your documents. Tap a preset dot to use it. Tap it again, or long-press it, to edit its colour and thickness.

**Navigation**
- **Contents** (bottom bar): a full view with *Chapters* (an outline that folds, with the current chapter marked), *Pages* (thumbnails, all, bookmarked or with handwriting) and *Bookmarks*.
- **Bookmarks**: tap the bookmark in the top bar. Each one is named after its chapter automatically, and you can rename or delete it. Bookmarked pages show a ribbon on the page itself.
- **Search**: full-text search of searchable PDFs and EPUBs as you type. Results are grouped by page, with chapter names and highlighted snippets. A floating "3 of 27" bar lets you step through matches while reading.
- **Page slider** (tap the page number in the title): chapters split the track (the current one is tinted), and bookmarks, notes and search hits sit as markers above it. Tap a marker to jump there. While you drag, a bubble previews the page, with its chapter and note.
- **Back chip**: after any jump (contents, a note, a search hit, the scrubber) a "Back to page N" chip takes you back where you were; tap it again to hop forward. It disappears once you read on.
- Volume-key page turning, and a choice of swiping page by page or scrolling continuously.

**File library (the home screen)**
- **Files**: a *Continue reading* card, filters for favourites and files with notes, and your files as covers or as a list. Search finds titles and notes.
- **Notes**: the saved passages of all your files in one list. Tap one to open the file there.
- **Collections** (e.g. Lectures, Papers, Books): add files from a file's ⋮ menu → *Collections…*, long-press a collection to rename or delete it. A file can be in several.
- Sorting (last opened, date added, title) and a grid or list layout.
- **One search for titles and notes**: matching notes from every file show above the matching files.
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
  data/Library.kt          file library (import, favorites, recents, collections), per-document meta
  data/Export.kt           merge-on-export, share, save-as
  reader/ReaderView.kt     page surface: layout, tiled hi-res zoom, gestures, stylus ink, straight lines, note badges
  reader/ReaderController.kt  per-document state: bookmarks, search, autosave
  ui/LibraryScreen.kt      library: files, collections, notes of all files, search
  ui/ReaderScreen.kt       reader layout, ⋮ menu, highlight popup
  ui/ReadingBars.kt        top bar, page slider, Back chip, tool wheel, selection card, note composer, notes dock
  ui/Toolbar.kt            the ribbon (top, left or right), tool settings
  ui/Bars.kt               bottom bar, Android's strip, view headers, chips, fold handles
  ui/FullViews.kt          Contents (chapters, pages, bookmarks), Notes and Search
  ui/Theme.kt              light and dark colours, display choices; ui/Ph.kt the icons
```
