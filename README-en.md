# PocketQuiz — offline question-based learning

*Other languages: [Português](README.md) · [Español](README-es.md)*

**PocketQuiz** is a native Android application for studying and practicing multiple-choice questions across different subjects, exams, and learning goals. It is developed with **Kotlin, Jetpack Compose, and SQLite** and designed to work **without an Internet connection**.

> **Offline-first principle:** no account, login, remote server, synchronization, or Internet connection is required for studying. The APK includes **one HRPP 2024 demonstration bank** that loads on first launch if the library is empty. **All other question banks are supplied and imported by the user** from local files. The app does not automatically search for or download question banks.

## PocketQuiz identity and languages

PocketQuiz has not been released. Its public and internal identities now match: application ID and namespace `br.com.pocketquiz`, local SQLite file `pocketquiz.db`, and JSON backup format `pocketquiz_backup_v1`. No migration of published installations is required. Exported backup filenames use `pocketquiz-backup-`.

Imported file names become bank titles **without the extension**; hyphens (`-`) are displayed with spaces (` - `). Bank renaming and deletion are centralized in **Settings → Manage question banks**, with deletion confirmation.

You can select **Portuguese, English or Spanish** in **Settings → Language**. This choice persists across restarts. Imported questions and comments are left in their original language.

To upgrade test builds in place, both APKs need the same signing certificate; see [signing and data protection](docs/ASSINATURA-E-DADOS.md).

## Implemented features

| Area | Available functionality |
| --- | --- |
| Banks | Import local JSON files or paste JSON; list and remove banks |
| Questions | Question text, 2–10 answer choices, answer key, **one optional comment**, embedded Base64 images |
| Organization | Filters by topic/subject, unanswered, incorrect, and favorite questions |
| Practice | Select and confirm answers, navigate, shuffle, review questions |
| Mock exams | Timed sessions with summaries of correct, incorrect, and unanswered questions |
| Analytics | Performance by topic and bank, plus exam-session history |
| Favorites | Bookmark questions for later review |
| Local storage | Questions, answers, favorites, and sessions persisted in SQLite |
| Backup | Export individual banks or complete JSON backups and restore backups |

**Not implemented:** online synchronization, in-app bank downloads, direct CSV/ZIP/PDF bank import, remote image downloads, automatic deduplication, or clinical/academic verification of answer keys.

## Included example bank

On the **first launch**, if the local library is empty, the app imports **HRPP 2024 (Exemplo)** from `public/assets/aistudio/HRPP-2024_e074d6e6.json` bundled in the APK. A preference tracks successful initial loading; if the user later removes that bank, it will not automatically reappear. This example works offline. A separate fictional sample is kept in [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json).

This example is the **only exception** to user-initiated imports. Distribution rights for actual examinations and accompanying materials should be checked before sharing.

## Answer history, spaced review and data safety

The app now records **each answer attempt** (date, selected choice, correctness, mode and time), rather than only the latest answer. **Statistics** include daily progress and average answer time by topic. The **Revisões de hoje** (Today's reviews) filter selects questions due for revision. Correct answers progressively move through 1, 3, 7, 14, 30, 60 and 120-day intervals; errors reset the interval.

Questions have a stable identity calculated from the prompt and choices, or read from a valid `id`. Reordering questions does not change their identity. Questions marked `"anulada": true` or with answer `"ANULADA"` are preserved but excluded from graded sessions.

Full JSON backups now contain attempts and review schedules. On restore, **same-name banks with exactly matching question content** can be merged without discarding existing progress, even when reordered. Different banks are imported separately. Older backups remain supported; this is **not cloud synchronization**.

**Data safety:** Android Back does not delete banks. Do not uninstall the app or clear its storage when testing a new APK before exporting a backup: test builds signed by different keys cannot be upgraded in place. Persistent test signing is available only after configuring repository secrets.

See [APK signing and data preservation](docs/ASSINATURA-E-DADOS.md) and the [medium-priority roadmap](ROADMAP.md). Historical attempts prior to this version are not invented.

## Importing your own banks

1. Obtain a JSON file from a source that allows its use. You can download it beforehand or transfer it from a computer.
2. Save the `.json` file to the device (for example, Downloads).
3. In the app, go to **Configurações → Importação → Importar banco JSON do dispositivo** (Settings → Import → Import JSON bank from device; UI labels currently remain in Portuguese).
4. Select the file using the Android document picker; for small banks you can choose **Colar JSON** (Paste JSON).
5. After validation, the bank is stored locally **under the imported JSON filename (including `.json`)** and can be accessed in **Meus bancos** (My banks), including in airplane mode.

Several independent banks are supported. Every import creates another bank, even when the same file was previously imported. Removing a bank also removes the associated recorded progress.

### Accepted JSON format

The main format is a UTF-8 JSON array, as illustrated by [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json):

```json
[
  {
    "numero": 1,
    "temas": ["Neurologia", "Exemplo"],
    "tipo": "objetiva",
    "pergunta": "Fictional question.",
    "opcoes": ["Choice A", "Choice B", "Choice C"],
    "gabarito": "Opção B",
    "comentario": "Optional teaching comment."
  }
]
```

Several English/Portuguese aliases are recognized; an object root can contain `questoes`, `questions`, or `items`. Answers can be a letter, equivalent label, 1-based number, or exact option text. **Do not use 0-based numeric answers.** Details are in [docs/FORMATO-DE-BANCOS.md](docs/FORMATO-DE-BANCOS.md).

- Import limit: **50 million characters** and **50,000 questions**. The current implementation works in memory; large files need testing on lower-memory devices.
- Each question requires **2–10 nonempty choices** and one valid answer.
- Offline images must be embedded as `data:image/jpeg;base64,...`, `data:image/png;base64,...`, or `data:image/webp;base64,...`. URLs are **not** fetched.
- Current question type: **single-answer multiple choice**; multiple-answer and essay questions need dedicated support.

### One optional comment per question

A question may have **zero or one comment**. The importer normalizes `comentario`, `comentarios`, `explicacao`, `explanation`, `comment`, and `comments` into **one text field**. For new banks, use `comentario`. Old objects including an author, or arrays of historical comments, are converted into one text value. If several legacy fields contain different texts, they are combined to avoid silently discarding them.

In **Study mode**, the comment appears **only after the answer is confirmed**. In **Timed Exam mode**, it stays hidden until the post-submission review. A missing comment produces no empty section. The text is preserved in SQLite, question exports, and JSON backups.

## Practice, mock exams, and progress

Open a bank, select a topic/filter, optionally shuffle the order, and start practice or a timed mock exam. **Start study** automatically resumes at the next unanswered question after the latest saved answer, wrapping around if necessary. Once every question in the selected set has been answered, it starts from the first question again. This also respects topic filters; shuffled sessions prioritize an unanswered item in the new random order. Timed exams always start from the beginning. Practice reveals the answer key and optional comment after confirmation; a timed exam exposes corrections during the review after submission. Recorded results and favorites are stored in the app's **private SQLite database**. Performance summaries and specialty-level reviews are available.

## Backup and transfer

Under **Configurações → Backup e exportação** (Settings → Backup and export), you can:

- Export a **complete JSON backup**, including banks and recorded progress.
- Export an individual bank **with questions only** for import on another installation.
- Export a single bank **including answers, favorites, and mock exams**, or restore a complete backup.
- Copy/paste a backup as JSON (not recommended for very large files or sensitive data).

Files are saved to a user-selected location through Android's document picker. Restore **adds** banks; it does not automatically replace or merge existing banks or remove duplicates. Save a separate backup before uninstalling the app or clearing its data. Android automatic backup is disabled; the intended mechanism is **manual JSON export**.

## Building and testing

**Requirements:** Android Studio compatible with **Android Gradle Plugin 8.13.0**, **Kotlin 2.1.0**, **JDK 17**, and **Android SDK 35**. Supported devices: **Android 8.0 (API 26) and later**.

1. Clone or download this repository and open its root in Android Studio.
2. Synchronize Gradle; an Internet connection may be needed **during development** to download SDK components and dependencies.
3. Run the `app` configuration on a physical device or emulator, or assemble the debug APK.
4. With Gradle installed, use `gradle :app:testDebugUnitTest :app:assembleDebug`; on Linux/macOS you may also use `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
5. After a successful build, the debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. [GitHub Actions](https://github.com/pablopcsantos/pocket-quiz-app/actions/workflows/android.yml) can also run tests and publish the debug APK artifact.

Android's standard debug signing handles the keystore; no `debug.keystore` needs to be committed.

### Suggested checks

- On first run, confirm HRPP 2024 loads once and is not duplicated after restarting. Removing it should not trigger another automatic import.
- Import [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json), answer questions, restart the app, and verify progress persists.
- Import files with and without `comentario` and check that **one** comment appears after answering, never as an empty block.
- Start a timed mock exam and confirm that answers/comments remain hidden until submission.
- Test **airplane mode** with locally saved JSON, embedded Base64 images, filters, review, favorites, exams, and statistics.
- Export and restore banks/backups; verify answer keys, comments, and recorded progress.
- Invalid JSON, an invalid answer key, or an empty option should fail without partially importing a bank.
- Test large banks and images on physical devices; memory/performance testing remains incomplete.

## Architecture and privacy

- **UI:** Jetpack Compose / Material 3; ViewModel and StateFlow.
- **Storage:** private SQLite database (`QuizStore`), without remote services.
- **Import:** Android Storage Access Framework, with local parsing and validation.
- **Backup:** manually saved/restored JSON controlled by the user.
- **Connectivity:** `AndroidManifest.xml` does **not** request `INTERNET` permission; none is needed for normal use.
- **Content:** the HRPP 2024 demonstration bank is bundled and loaded once on an empty first-run library; other banks are imported locally at the user's request. Redistribution of actual exam content may require permission.
- **Source:** independent implementation drawing on generic quiz-app architecture ideas; no GPL-3.0 Nazo implementation code was incorporated.

The software does **not** independently verify the accuracy, authenticity, or licensing status of imported questions and answer keys.

## Project status

**Development version 0.1.0.** Additional real-device tests and corrections may be necessary. Planned improvements include CSV/ZIP import with images, streaming imports, duplicate detection, and expanded mock-exam options.

## 👤 Authorship and development

**PocketQuiz** is a native Android application independently developed by **Pablo Phillipe Cândido dos Santos** for offline, question-based study across different fields of knowledge. It supports user-imported JSON banks, mock exams, and local performance tracking.

Generative artificial intelligence tools were used as **development aids**. The author remains responsible for the project's **design, implementation, integration, and verification**; this assistance does not confer authorship on the tools.

Currículo Lattes: [http://lattes.cnpq.br/9500873674712528](http://lattes.cnpq.br/9500873674712528)
