# SlixCatalog

A lightweight, playful Android app for browsing, searching, matching, and writing **Magic ISO15693 / SLIX-L** tags using standard Flipper Zero `.nfc` files.

---

## Hardware Requirements (Important)

> **Magic (UID-Changeable) Tags Required**  
> SlixCatalog **only** works with **Magic** ISO15693 / SLIX-L tags whose UID can be rewritten — such as the Magic SLIX-L / Magic SLIX2 tags from [rfidfriend.com](https://rfidfriend.com) (**Normal Mode**), or AliExpress / PiSwords TAG-it magic tags (**Special Mode**, which requires saving the tag's original Factory UID first).  
>
> Standard factory-locked RFID / SLIX-L tags (such as the standard tags used with TeddyCloud) **cannot** have their UID changed and are not supported by this app.

---

## Features

* **Manual GitHub Catalog Sync:** Downloads the single repository zip archive (default: `nortakales/flipper-zero-tonies`) plus community artwork & tracklist metadata (`tonies.json`) on demand — zero GitHub API rate-limit issues.
* **Dynamic Language Support:** Automatically discovers all language folders in the synced repo (`English`, `French`, `German`, and any future languages added upstream). Defaults to `English` and is customizable in Settings.
* **Fast Browse & Search:** Switch between a visual **Figurine Grid** and **By Series** view, filter by **★ Favorites** or **Recently Written**, and search by figurine name, series, or track/song title.
* **Lightweight On-Demand Artwork:** Displays a friendly figurine placeholder while artwork loads on-demand into a bounded 100 MB disk cache.
* **Custom `.nfc` Library + Plex-Style "Match":** Import your own Flipper Zero `.nfc` files and match poorly named or custom files against the metadata database (or assign a custom title & gallery photo). Manual matches also work for repo entries and survive future repo syncs.
* **Safe Write & Read-Only Identify:**
  * Writing is only armed after tapping **Write to Tag** on a figurine's detail screen.
  * **Identify Tag** is strictly read-only (reads only the tag's UID) to tell you which figurine is currently on a blank-looking magic disc.
* **Timestamped Backups:** Export and restore your custom `.nfc` files, manual matches, custom photos, and Favorites in a single `SlixCatalog_backup_YYYYMMDD_HHmmss.zip`.
* **Light-First Theme:** Warm, toy-box inspired Light Mode by default, with a Light / Dark / System toggle and playful accent color swatches.

---

## Credits & Inspiration

* Inspired by [Julienbxl/SLI-Writer](https://github.com/Julienbxl/SLI-Writer) and its documentation of Magic ISO15693 / SLIX-L Normal & Special write sequences (including omitting Gen2 `0x47`, which bricks magic SLIX-L cards).
* Syncs user-configured Flipper `.nfc` repositories (default: [nortakales/flipper-zero-tonies](https://github.com/nortakales/flipper-zero-tonies)).
* Artwork and tracklist metadata powered by [toniebox-reverse-engineering/tonies-json](https://github.com/toniebox-reverse-engineering/tonies-json).
