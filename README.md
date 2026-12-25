# HikeLists

[![CI](https://github.com/tledkov/hike-lists/actions/workflows/ci.yml/badge.svg)](https://github.com/tledkov/hike-lists/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/tledkov/hike-lists)](https://github.com/tledkov/hike-lists/releases/latest)

**HikeLists** is an offline Android app for hikers and backpackers. Keep an inventory of
your gear, build packing checklists from it, see the total weight of your pack before
you leave home — and check things off as you pack.

- Works fully offline: no account, no ads, no analytics
- Requests no permissions at all, not even network access — your data stays on the device
- Metric and imperial weight units, light and dark theme
- English, Русский, Español, Deutsch, Français, Italiano, 中文

[Download](https://github.com/tledkov/hike-lists/releases/latest) ·
[User guide](#user-guide) ·
[For developers](#for-developers)

## Screenshots

| Lists | List editor | Item picker |
|:---:|:---:|:---:|
| <img alt="Lists" src="docs/screenshots/lists.png" width="220"> | <img alt="List editor" src="docs/screenshots/list-editor.png" width="220"> | <img alt="Item picker" src="docs/screenshots/item-picker.png" width="220"> |
| **Inventory** | **Settings** | |
| <img alt="Inventory" src="docs/screenshots/inventory.png" width="220"> | <img alt="Settings" src="docs/screenshots/settings.png" width="220"> | |

## User guide

### Installation

1. Download the APK from the [Releases page](https://github.com/tledkov/hike-lists/releases/latest).
   The file is named `hikelists-<version>.apk`.
2. Open the downloaded file. Android will ask you to let the app you downloaded it with
   (browser or file manager) install unknown apps — allow it.
3. Follow the installation prompts.

Requirements: Android 8.0 or newer. To update, install a newer APK over the installed
app — your data is kept.

### First steps

On the first launch HikeLists comes with sample data — 5 categories, about 30 gear items
and two sample lists — so you can try everything right away. Edit or delete the samples
and add your own gear.

### Inventory

The **Inventory** tab is the catalogue of your gear. Each item has a name, a category,
a weight and optional notes.

- Swipe through the tabs above the list to browse categories. **All items** shows
  everything, including items without a category.
- The magnifier searches items by name; the arrows button sorts by name or by weight.
- **+** adds an item. Tap an item to edit or delete it. The weight is entered in the
  units selected in the settings: whole grams, or ounces to one decimal place (`12.5`).
- A deleted item disappears from all lists that contained it.

### Lists

The **Lists** tab shows your checklists with the total weight and the number of items.
The colored stripe on the left is the list color.

- **+** creates a new list.
- The copy button duplicates an existing list (handy for a recurring trip) and opens
  the copy for editing.
- Tap a list to open it in the [list editor](#list-editor).

### List editor

- The list name is edited right in the header.
- Tap the circle to mark an item as packed, tap it again to unmark.
- Tap **×N** to change the quantity: use the − / + buttons or type a number.
- The trash icon removes an item from the list. The item itself stays in the inventory.
- **+** opens the [item picker](#item-picker).

Between the header and the items, a summary row shows the **total weight** of the list.
It is updated as you edit — no need to save first. Once you start checking items off,
the row also shows how many are packed, for example `2/12`:

- While some items are still unpacked, the counter is highlighted. Tap it to scroll the
  list to the first unpacked item.
- When everything is packed, the counter turns green and no longer reacts to taps.
- With nothing checked the counter is hidden. An empty list has no summary row.

Toolbar buttons, left to right:

| Button | Icon | Action |
|---|---|---|
| Save | Floppy disk | Writes the changes and stays in the editor. |
| Toggle checked | Checked box | Checks all items, or unchecks them all if they are already checked. |
| Color | Painter's palette | Shows the color palette of the list. |
| Share | Connected dots | Sends the checklist as text — see [Sharing a list](#sharing-a-list). |
| Delete | Trash can | Deletes the list. |

> **Changes are not saved automatically.** Tap **Save** to keep them. Leaving the editor
> with the back button or the arrow without saving discards unsaved changes.

### Item picker

The picker shows your whole inventory with the same search and sort. A green check mark
means the item is already in the list. Tap a row to add the item or to remove it from the
selection, then tap **Save** to apply. Going back without saving cancels the changes.

### Sharing a list

**Share** sends the checklist as plain text in Markdown. It reads well in any messenger
and renders as a real checklist where Markdown is supported:

```
# Weekend hike

**Total: 8.0 kg — 12 items**

- [ ] Tent 2 person — 2600 g
- [x] Headlamp — 120 g
- [x] Hiking socks pair ×2 — 70 g
```

### Settings

- **Weight units** — metric (g, kg) or imperial (oz, lb). The default is picked from
  your device locale. Items are shown and entered in g or oz, list totals in kg or lb.
  The weight itself is always stored in grams, so switching the units never loses data.
- **Edit categories** — add, rename, recolor and delete categories. When a category is
  deleted, its items stay in the inventory under **All items** without a category —
  open an item to assign it to another one.

### Backup, restore and import

| Setting | What it does |
|---|---|
| **Backup data (ZIP)** | Saves all data — categories, items, lists with quantities and check marks — to a ZIP file you choose. |
| **Restore data (ZIP)** | **Replaces all current data** with the content of a backup (asks for confirmation first). |
| **Import equipment (CSV)** | Adds items from a CSV file. The existing data is kept; imported items have no category. |

The CSV file must start with the header line `name,description,weightGr`. The weight is a
whole number of grams; fields containing commas or quotes are enclosed in double quotes:

```csv
name,description,weightGr
Tent 2 person,Factory weight without stakes,2600
"Sleeping bag, comfort 0 °C",,1500
```

### Privacy

HikeLists requests no permissions — not even network access — and contains no ads or
analytics. Your data never leaves the device on its own: it can only leave when you
create a backup or share a list yourself.

### Feedback

Found a bug or have an idea? Please
[open an issue](https://github.com/tledkov/hike-lists/issues).

## For developers

- **Stack**: Kotlin, XML Views + ViewBinding (no Compose), Material Components,
  Navigation Component, Room, ViewModel + LiveData/Flow, coroutines. No DI framework —
  dependencies are wired manually in `App.kt`.
- **Layers**: `domain` (pure Kotlin models) → `data` (Room, repositories) →
  `ui` (fragments, view models, adapters).
- **Requirements**: Android SDK 34 and JDK 17+ (CI uses JDK 21).
- **Build**: `./gradlew :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
- **Tests**: `./gradlew :app:testDebugUnitTest` (JUnit 4 + Robolectric) and
  `./gradlew :app:connectedDebugAndroidTest` (a device or an emulator is required);
  `./gradlew :app:lintDebug` for lint.
- **CI**: every push and pull request is built and checked with unit tests and lint
  (`.github/workflows/ci.yml`). Instrumented tests run on demand (`instrumented.yml`).
- **Release**: the version lives in the `VERSION` file (`major.minor.patch`); `versionCode`
  is derived from it. A change of `VERSION` on `main` (or a manual workflow run) triggers
  `release.yml`: it builds a signed AAB and APK, creates the `v<version>` tag and publishes
  a GitHub Release with `hikelists-<version>.apk` and `hikelists-<version>.aab`. Signing
  keys are kept in GitHub Secrets and are never committed.
- **Project documentation** (in Russian): [AGENTS.md](AGENTS.md) — rules and the entry
  point for AI agents and contributors; [PROJECT.md](PROJECT.md) — architecture,
  conventions and known pitfalls; [PLAN.md](PLAN.md) — roadmap.

## License

[MIT](LICENSE) © Taras Ledkov <tledkov@apache.org>
