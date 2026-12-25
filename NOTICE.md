# Third-Party Notices — Habitat Companion V3 (`AGPL-3.0-or-later`)

Habitat Companion V3 integrates contracts, patterns, or subsets from the following projects.
Exact commit SHAs and snapshot dates will be recorded per slice upon import.

- **Curbox (`curbox-app/curbox-android`)** — GPL-3.0-or-later (IPC/AIDL contract & goal-lock patterns; combined work under AGPL-3.0-or-later).
- **PennyWise (`sarim2000/pennywiseai-tracker`)** — AGPL-3.0 (`parser-core` subset for on-device Egypt SMS/notification parsing, Slice 1 & Slice 4 sliding-window dedup + ingestion paths).
- **openGym (`DuarteSantos8/openGym`)** — AGPL-3.0 (SAF JSON backup/export schema compatibility, Slice 4 version-resilient workout & PR importer).
- **Tasks.org (`tasks/tasks`) / OpenTasks (`tasks/opentasks`)** — GPL-3.0 / Apache-2.0 (`org.tasks.opentasks` ContentProvider contract & `org.tasks.permission.READ_TASKS`).
- **AnkiDroid (`FlashCardsContract.kt`)** — All-permissive contract header preserved verbatim (no LGPL `AddContentApi` write code bundled).
- **kizitonwose/Calendar (`com.kizitonwose.calendar:compose:2.10.1`)** — MIT License.
- **AndroidX / Jetpack (Material 3, Health Connect `1.1.0`, Room, DataStore)** — Apache-2.0 (native Compose segmented card corner morphing in Slice 5A inspired by Material 3 Expressive segmented shapes; zero GPL-3.0-only or proprietary UI code copied).
- **ZXing Core (`com.google.zxing:core:3.5.3`)** — Apache-2.0 (pure-Java QR code matrix encoder for Slice 6 LAN pairing; zero `CAMERA` permission or Play Services).