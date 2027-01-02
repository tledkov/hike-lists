# HikeLists

[![CI](https://github.com/tledkov/hike-lists/actions/workflows/ci.yml/badge.svg)](https://github.com/tledkov/hike-lists/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/tledkov/hike-lists)](https://github.com/tledkov/hike-lists/releases/latest)

[Русский](README.md) · **English**

**HikeLists** is an offline Android app for hikers and backpackers. Keep an inventory of
your gear, build packing checklists from it, see the total weight of your pack before
you leave home — and check things off as you pack.

- Works fully offline: no account, no ads, no analytics
- Requests no permissions at all, not even network access — your data stays on the device
- Check things off in a dedicated checklist; see where the weight goes — by category,
  base gear and consumables — and share the report as a picture
- Set a target weight for the list — the app warns you when it is exceeded
- Sort lists by name, weight or date — or drag them into your own order
- Hierarchical lists: sublists for a backpack, a duffel bag and carry-on luggage
- Metric and imperial weight units, light and dark theme
- English, Русский, Español, Deutsch, Français, Italiano, 中文

[Download](https://github.com/tledkov/hike-lists/releases/latest) ·
[User guide](#user-guide) ·
[For developers](#for-developers)

## Screenshots

| Lists | List editor | Checklist |
|:---:|:---:|:---:|
| <img alt="Lists" src="docs/screenshots/lists.png" width="220"> | <img alt="List editor" src="docs/screenshots/list-editor.png" width="220"> | <img alt="Checklist" src="docs/screenshots/checklist.png" width="220"> |
| **List statistics** | **Inventory** | **Item picker** |
| <img alt="List statistics" src="docs/screenshots/list-stats.png" width="220"> | <img alt="Inventory" src="docs/screenshots/inventory.png" width="220"> | <img alt="Item picker" src="docs/screenshots/item-picker.png" width="220"> |
| **Settings** | **Statistics: sublists** | **Lists: nested list** |
| <img alt="Settings" src="docs/screenshots/settings.png" width="220"> | <img alt="Sublists in statistics" src="docs/screenshots/list-stats-sublists.png" width="220"> | <img alt="Lists in manual sort mode: Luggage and Carry-on nested under Yenisei trip" src="docs/screenshots/lists-manual.png" width="220"> |
| **Food: planner** | **Food: report & shopping** | |
| <img alt="Meal planner: days and meals" src="docs/screenshots/food-planner.png" width="220"> | <img alt="Food plan report: summary, chart and shopping" src="docs/screenshots/food-report.png" width="220"> | |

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

On the first launch HikeLists comes with sample data — 6 categories, 34 gear items,
a hierarchical "Yenisei trip" list (with "Luggage" and "Carry-on" sublists) and the
[food plan](#food-planning) for that trip — so you can try everything right away.
Edit or delete the samples and add your own.

### Inventory

The **Inventory** tab is the catalogue of your gear. Each item has a name, a category,
a weight and optional notes. The colored stripe on the left of a row is the category
color; items without a category have a gray one.

- Swipe through the tabs above the list to browse categories. **All** shows
  everything, including items without a category.
- The magnifier searches items by name; the arrows button sorts by name or by weight.
- **+** adds an item. Tap an item to edit or delete it. The weight is entered in the
  units selected in the settings: whole grams, or ounces to one decimal place (`12.5`).
- **Long-press** an item to start **multi-select**: taps check and uncheck items,
  the toolbar shows "Selected: N". Two actions — **change category**
  (including "No category") and **delete** the selected ones with a confirmation.
  ✕, the Back button, or unchecking the last item closes the selection;
  switching tabs resets it as well.
- A deleted item disappears from all lists that contained it.

### Lists

The **Lists** tab shows your lists with the total weight, the number of items and
the last saved time. The colored stripe on the left is the list color.

- The arrow button sorts the lists: **by name** (A–Z or Z–A), **by weight**
  (light or heavy first), **by date modified** (newest or oldest first;
  newest first is the default) or **manually**. The choice is remembered.
- Cards are draggable in **any** sort mode — just pull the card itself.
  In manual sort, dragging changes both the order and the hierarchy;
  in the other modes it changes only the hierarchy: the card settles into its
  sorted position inside the new sublist, and the order stays as is.
- **+** creates a new list.
- The copy button duplicates an existing list — along with all of its sublists,
  items, check marks and target weights — and opens the copy for editing.
  The same **Copy** action is available in the card menu.
- Tap a list to open it in the [list editor](#list-editor).
- Long-press a list to open a menu: **Checklist** — a direct jump to the
  [checklist](#checklist) for packing, without entering the editor;
  **Copy** — a copy of the list with all of its contents; **Move list** —
  moves it in the hierarchy; **Delete** — removes the list
  along with all of its sublists.

**Hierarchical lists.** A list can contain other lists — handy when your luggage
is packed in more than one place: a backpack, a duffel bag, carry-on luggage.

- The parent card shows the **whole luggage**: the combined weight and item count
  of all of its sublists; sublists are nested under it with an indent.
- Drag a list **below and to the right** of another one — it becomes its
  sublist (as in outliners); the whole subtree moves together. This works in
  any sort mode; in manual sort, dragging also arranges the card order.
- **Move list** from the context menu shows all valid targets: the list tree
  plus the **Top level** entry — works in any sort mode, not just manual.
- A sublist is configured like any other list: its own color and target weight.
- Deleting a list deletes its contents too — sublists and their items.

### List editor

- The list name is edited right in the header.
- Tap **×N** to change the quantity: use the − / + buttons or type a number.
- The colored stripe on the left of a row is the category color of the item;
  the second line is its description from the inventory (when present).

Below the items of the list itself come **sections of its sublists**: a divider with
the sublist's name, color and weight, and its items underneath.

**Long-press** an item (yours or one from a sublist) to start **multi-select**:
taps check and uncheck items, the toolbar shows "Selected: N". The actions:

- **Edit** — change the item in the inventory (name, weight, category);
  the action is shown when exactly one item is selected;
- **Move** — relocate the selected items to another sublist or back into the
  list itself; the quantity and the check mark move with each item;
- **Remove item** — remove the selected items from whichever list they are in;
  the items themselves stay in the inventory.

✕, the Back button, or unchecking the last item closes the selection.

Moving and removing items are draft edits like everything else in the editor:
they are written by **Save** (or by opening the checklist). Leaving without
saving cancels them too.

Between the header and the items, a summary row shows the **total weight of the
luggage**: the list's own items plus all of its sublists. It is updated as you
edit — no need to save first. Tap the row to open the
[list statistics](#list-statistics).

Toolbar buttons, left to right:

| Button | Icon | Action |
|---|---|---|
| Add item | **+** | Opens the [item picker](#item-picker). |
| Checklist | List with check marks | Saves the list and opens the [checklist](#checklist) for packing. |
| Save | Floppy disk | Writes the changes and stays in the editor. |
| More | Three vertical dots | Opens the menu: **Editing**, **Share** and **Delete**. |

**Editing** in the menu opens the list properties screen: the **target weight**
(a baggage allowance — for example, an airline limit; an empty field removes it),
the **description** shown on the list card, and the list **color**. The color is
picked from a palette of 12 colors; the palette scrolls sideways on narrow
screens and settles on a whole swatch, the selected one marked with a ring
in the theme's text color. The multicolored **flower** button (behind a thin
divider line) opens a custom color picker — hue, saturation and brightness.

The summary row then shows `Total: 10.0 kg / 20.0 kg`, and turns red when
the limit is exceeded. The [statistics](#list-statistics) screen shows
by how much you are over.

> **Changes are not saved automatically.** Tap **Save** to keep them. Leaving the editor
> with the back button or the arrow without saving discards unsaved changes. Opening
> the checklist is the one exception: it saves the list first.

### Checklist

The checklist is for packing. Every item has a checkbox; tap the row or the checkbox
to mark the item as packed. Marks are saved immediately — there is no Save here.

The checklist of a parent covers the **whole luggage**: first the items of the list
itself, then the sections of its sublists with their items. The counter in the
header counts the entire tree, for example `2/27`.

Checked items move below a divider, get struck through and dimmed, as in a usual
checklist. The order inside both halves is the order of the list. The counter turns
green once everything is packed.

The checked-box button in the toolbar checks all items, or unchecks them all if they
are already checked — handy before the next trip.

### List statistics

The statistics screen shows where the weight of the luggage goes — across the items
of the list and all of its sublists:

- a ring chart of the weight by category, with the total in the center;
- the weight of the **Big three** gear (backpack, shelter, sleeping bag), of the
  **base gear** and of the **variable** gear (food, fuel and other consumables);
- a table of the weight and share of every category;
- a mini-table **by sublist**: the weight of each sublist and its target weight,
  if one is set — `4.7 kg / 3.0 kg`, in red when exceeded;
- the **target weight** of the list itself, if one is set — with the excess shown
  in red when it is exceeded.

The three groups follow the category flags — see [Settings](#settings). Items without
a category count as base gear. The report is built from what you see in the editor,
including unsaved changes.

**Share** in the toolbar sends the report as a picture (PNG). The picture is always
light, in both app themes, so it stays readable in any messenger.

### Food planning

The **Food** tab plans trail food: how much of each product to pack and what
to cook on each day. Three tabs: **Plans**, **Meals** and **Products**.

**Products** is the food catalog. Every product has a group (for colored stripes and
the shopping summary — "Cereals", "Meat" and so on; the group list is edited in
[Settings](#settings)) and a measure type:

- **Bulk** — meals are entered as a weight, in the units selected in the settings
  (buckwheat, dried meat);
- **Pieces** — meals are entered as a number of units with the weight of one unit
  and its label (tea — 2 packs × 2 g, candy — 2 pcs × 15 g).

The **"Not normalized per person"** checkbox is for whole-group products: cans of
stew are taken as they are, regardless of the number of participants.

**Meals** are reusable dishes ("Dinner 1: Buckwheat with meat") with per-serving
ingredients, quantities and a recipe note. A meal is tagged with a meal type:
Breakfast, Snack, Lunch or Dinner.

**Plans** is the planner. Inside: a parameter bar (number of days, dates, number of
participants), a **"Shared for the trip"** section for trip-wide products (oil, salt,
spices) and day sections with meal slots:

- tapping a slot opens the meal picker with a "was on the previous day" hint, so the
  same dish is not repeated two days in a row;
- weights are recalculated on the fly: serving weight, day weight, the total and the
  average weight per day;
- for a group, quantities of normalized products are multiplied by the number of
  participants;
- **Fill days with a template** assigns chosen meals to all days at once.

Tapping the "Total" row opens the **food plan report**: the total weight for the group
and per person, the average weight per day with the day spread, a chart by product
group, the shopping summary (pieces and weight) and the "Days × Meals" table. The
**Share** button exports offline:

- the shopping table or the day schedule to the clipboard (TSV — paste into cell A1
  of a Google Sheet and the columns split themselves);
- as a CSV file (UTF-8) via Save/Share;
- as a Markdown summary for your hiking group chat.

**"Add to gear list"** in the planner's menu adds the plan to a
[list](#lists) as a single "Food plan: \<name\>" entry with the total weight — and
updates that weight when invoked again. The entry goes to the category with the
**"Food"** flag (see [Settings](#settings)); the flag can be enabled on any category —
where to put the plan is up to you.

Food follows the weight-units setting: display and input in g/kg or oz/lb,
storage is always in grams, and exported tables (TSV/CSV/Markdown) are always
in grams. The sample "Yenisei trip — food" plan (7 days) is filled in
on the first launch.

### Item picker

The picker shows your whole inventory with the same search and sort. Highlighted rows
are the items already in the list. Tap a row to add the item or to remove it from the
selection, then tap **Save** to apply. Going back without saving cancels the changes.

### Sharing a list

**Share** in the editor's menu sends the checklist as plain text in Markdown. It reads
well in any messenger and renders as a real checklist where Markdown is supported:

```
# Yenisei trip

**Total: 14.8 kg — 27 items**

## Luggage — 13.2 kg

- [ ] Hiking backpack 60 L — 1800 g
- [ ] Tent 2 person — 2600 g
- [ ] Trail food, 1 day ×7 — 600 g

## Carry-on — 1.7 kg

- [x] Documents and cash — 150 g
- [ ] Headlamp — 120 g
```

The total covers the whole luggage — your own items plus the sublists as `##` sections.

The statistics screen has its own **Share** — see [List statistics](#list-statistics).

### Settings

- **Weight units** — metric (g, kg) or imperial (oz, lb). The default is picked from
  your device locale. Items are shown and entered in g or oz, list totals in kg or lb.
  The weight itself is always stored in grams, so switching the units never loses data.
- **Edit categories** — add, rename, recolor and delete categories; drag rows to
  reorder them (the same order drives the inventory tabs and the dropdown lists).
  When a category is deleted, its items stay in the inventory under **All**
  without a category — open an item to assign it to another one. Three flags drive
  the [list statistics](#list-statistics) and the food planner: **Big three** (tent,
  sleeping bag, backpack), **Variable weight** (consumables such as food or fuel —
  reported separately) and **Food** — the category for "Food plan: …" entries added
  from the [meal planner](#food-planning).
- **Edit product types** — the group catalog for the Food tab (name, color, drag to
  reorder). The same order drives the filter chips on the Products tab and the
  list in the product editor.

### Backup, restore and import

| Setting | What it does |
|---|---|
| **Backup data (ZIP)** | Saves all data — categories with their flags, items, lists with quantities, check marks, target weights and the sublist hierarchy, food catalogs and meal plans — to a ZIP file you choose. |
| **Restore data (ZIP)** | **Replaces all current data** with the content of a backup (asks for confirmation first). Backups made by earlier versions are accepted; their categories get the default flags. |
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
create a backup or share a list or a statistics report yourself.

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
  point for AI agents and contributors; [PROJECT.md](PROJECT.md) — stack/build and
  current state; [docs/agent/architecture.md](docs/agent/architecture.md) — architecture
  and conventions; [docs/agent/gotchas.md](docs/agent/gotchas.md) — known pitfalls;
  [PLAN.md](PLAN.md) — roadmap. The Russian README is
  [README.md](README.md).

## License

[MIT](LICENSE) © Taras Ledkov <tledkov@apache.org>
