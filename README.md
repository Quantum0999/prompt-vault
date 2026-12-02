# Prompt Vault

A small, local desktop workspace for the prompts you give AI coding assistants such as Claude Code, Cursor, Codex and GitHub Copilot.

Prompt Vault keeps your reusable instructions in one searchable library, remembers every previous version of each prompt, packages selected project files and instructions into a single Markdown document for an assistant, and keeps the instruction files those assistants read (`CLAUDE.md`, `.cursorrules`, `AGENTS.md`, Copilot instructions) in sync with your library.

Everything runs on your computer. There are no accounts, no cloud services, no AI APIs and no network access.

**New to the app? Read the [User Manual](USER_MANUAL.md).** It explains every feature in plain language.

![Prompt Library](docs/screenshots/library-light.png)

## Download

Ready-to-run apps with Java built in, so there is nothing else to install. All downloads are on the [Releases page](https://github.com/Quantum0999/prompt-vault/releases/latest).

| System | Download | How to start |
|---|---|---|
| **Mac** (Apple Silicon: M1 and newer) | [Prompt Vault - Mac.zip](https://github.com/Quantum0999/prompt-vault/releases/download/v1.0.0/Prompt.Vault.-.Mac.zip) (45 MB) | Unzip, drag **Prompt Vault.app** into Applications and double-click it. The first time, open **System Settings → Privacy & Security** and click **Open Anyway**. |
| **Windows** | [Prompt Vault - Windows.zip](https://github.com/Quantum0999/prompt-vault/releases/download/v1.0.0/Prompt.Vault.-.Windows.zip) (70 MB) | Right-click the zip, choose **Extract All**, open the folder and double-click **Prompt Vault.exe**. If Windows says *Windows protected your PC*, click **More info**, then **Run anyway**. |

The apps are not signed with a paid certificate, which is why macOS and Windows ask once before the first launch. To build and run from source instead, see [Running the application](#running-the-application).

## Features

**Prompt Library**
- Create, edit and delete prompts with a title, short description, category, tags and content
- A large monospaced editor that is comfortable for long instructions, with a live character and token count
- Search across titles, descriptions, content and tags; filter by category or by starred prompts
- Mark favourites and copy any prompt to the clipboard in one click
- Unsaved-change tracking: switching prompts or closing the window asks before discarding edits
- Rule-based autocomplete while you write (no AI involved, same input always gives the same result):
  - words already used in your prompts, most-used first, after three letters or with `Ctrl+Space`
  - `/` snippets such as `/rules`, `/steps`, `/format`, `/done`, `/tests` that insert a ready-made block
  - `@` file names from the project open in the Context Builder (`@src/Main.java`)
  - `Tab` accepts, arrow keys choose (then `Enter` also accepts), `Esc` closes; otherwise `Enter` starts a new line as usual

**Version History**
- Saving a change to a prompt's content automatically keeps the previous text as a numbered version
- Browse each prompt's versions with the date and time they were saved
- Compare any two versions (or a version and the current text) line by line
- Restore an old version; the current text is saved as a new version first, so nothing is lost

**Context Builder**
- Choose (or type) a project folder and browse it as a tree with check boxes
- Earlier Prompt Vault exports saved inside the project are recognised and skipped, so an export never ends up inside the next one
- Remove files or whole folders from the list with the × that appears on hover, or highlight rows and press Delete; **Restore removed** brings them back. Removing only affects the list, never the files on disk
- `.git`, `target`, `node_modules`, `.idea`, `build` and similar folders are skipped, as are compiled, binary and very large files (over 512 KB). Secret files (`.env`, `.env.*`, `.pem` keys and SSH keys) are never included
- Start the instructions from a library prompt or write your own
- Preview the generated document, see the file count, total size and an estimated token count (characters ÷ 4)
- Copy the Markdown to the clipboard or export it as a `.md` file; large selections are built in the background so the window never freezes
- Unreadable files are listed and skipped instead of stopping the export

**Agent Files**
- Install prompts from your library into the instruction file each assistant reads from a project: Claude Code (`CLAUDE.md`), Cursor (`.cursorrules`), GitHub Copilot (`.github/copilot-instructions.md`) or Codex (`AGENTS.md`)
- Prompt Vault remembers exactly what it wrote, so it can tell you when the file was **edited in the project**, when the **prompts changed** in your library, or when the file is **missing**, and shows a line-by-line diff
- One click to update or overwrite the file. Any text that would be lost is first saved as a `.bak` copy, and an earlier backup is never overwritten
- No accounts, API keys or network: it only reads and writes files on your computer

**Design**
- Light and Dark themes that share one design system, switchable instantly from the sidebar or Settings and remembered between launches
- A quiet, dense interface in the style of modern developer tools: sidebar with live counts and category filters, a toolbar on every pane, monospaced metadata, and a status bar showing what just happened
- Bundled Inter and JetBrains Mono fonts so the app looks the same on macOS, Windows and Linux
- Keyboard shortcuts: `Cmd/Ctrl + N` new prompt, `Cmd/Ctrl + S` save, `Cmd/Ctrl + F` search, `Cmd/Ctrl + 1–5` switch section

## Trying the Context Builder with the sample project

The repository includes [`sample-project/`](sample-project), a small Java "grade tracker" app made for testing the Context Builder. Open the Context Builder and press **Try the sample project** (shown when the app is started from this folder), or choose the folder yourself.

It contains ordinary source files to export, plus three things that are meant to be skipped: the `target/` build folder, a `.env` secrets file and a PNG image. Hover the scan summary for the breakdown.

## Trying Agent Files

1. Open **Agent Files** (`Cmd/Ctrl + 5`) and click **Install to a project**.
2. Choose a project folder (for example any empty test folder), pick a tool, tick a few prompts and check the preview.
3. Click **Install**. The file appears in the project and shows **In sync**.
4. Edit that file in any text editor and click the refresh button: it shows **Edited in project** with a diff of your edits, and offers **Overwrite file** (your edits are kept as a `.bak` file) or **Stop syncing**.
5. Change one of those prompts in the library and the file shows **Prompts changed**, with **Update file**.

![Agent file drift](docs/screenshots/agents-drift.png)

## Exported document format

````markdown
# Project Context

> Project: `my-app` · 2 files · Generated 21 Nov 2026, 18:10

## Instructions

Refactor these classes for readability...

## Project Files

### File: src/Main.java

```java
public class Main { ... }
```

### File: src/Student.java

```java
public class Student { ... }
```
````

## Technology

| Purpose          | Technology                         |
|------------------|------------------------------------|
| Language         | Java 17+                           |
| Interface        | JavaFX 21 (FXML + CSS)             |
| Build            | Maven                              |
| Storage          | SQLite through JDBC (`sqlite-jdbc`) |
| Files            | Java NIO                           |
| Tests            | JUnit 5                            |

## Requirements

- **JDK 17 or newer** (tested with JDK 21)
- **Maven 3.8 or newer**

JavaFX and the SQLite driver are downloaded by Maven automatically. You do not need to install a database.

Check your setup with:

```bash
java -version
```

```bash
mvn -version
```

`mvn -version` must report Java 17 or newer. If it shows an older Java, set `JAVA_HOME` to a newer JDK first.

## Running the application

From the project folder:

```bash
mvn javafx:run
```

On Java 24 and newer, Maven automatically adds two JVM options (see the `newer-jdk` profile in `pom.xml`) so JavaFX and the SQLite driver can load their native libraries without printing warnings. Nothing changes on Java 17–23.

The first launch creates the database automatically. The app opens with an empty vault; you can add four clearly labelled example prompts from the Overview screen or from Settings, and remove them again from Settings.

### Running on any computer (Windows, macOS, Linux)

Build one runnable file that contains the app, SQLite and JavaFX for every supported system:

```bash
mvn -Pdist package
```

This creates `target/prompt-vault.jar` (about 24 MB). Copy that single file to any computer with **Java 17 or newer** installed and start it with:

```bash
java -jar prompt-vault.jar
```

No Maven, no build step and no internet connection are needed on that computer. On most systems you can also double-click the jar.

**A real app with Java built in (no Java needed at all).** Java's `jpackage` tool wraps the jar and a small copy of Java into a normal desktop app. Run it on the system you want the app for, after `mvn -Pdist package`. On macOS:

```bash
mkdir -p target/jpackage-input && cp target/prompt-vault.jar target/jpackage-input/
jpackage --type app-image --name "Prompt Vault" --app-version 1.0.0 --icon packaging/icon.icns --input target/jpackage-input --main-jar prompt-vault.jar --main-class 'com.promptvault.Main$Launcher' --add-modules java.base,java.desktop,java.scripting,java.sql,jdk.jfr,jdk.unsupported,java.logging,java.xml --java-options "--enable-native-access=ALL-UNNAMED" --dest target/dist
```

This creates `target/dist/Prompt Vault.app` (about 100 MB), which opens with a double-click on any Apple Silicon Mac. On Windows, the same command with `--icon packaging/icon.ico`, run on a Windows PC, creates `target\dist\Prompt Vault\Prompt Vault.exe`. An app built this way is not signed, so on another Mac the first launch needs right-click → **Open**.

**A Windows app with Java built in.** `mvn -Pdist package` also creates `target/Prompt Vault.exe` (with the app icon), using Launch4j, which works from a Mac. The `.exe` looks for Java in a `runtime` folder next to it first, then for an installed Java 17+. To make a download that needs nothing installed, put a Windows copy of Java beside it and zip the folder:

```bash
mkdir -p "target/dist/windows/Prompt Vault"
cp "target/Prompt Vault.exe" "target/dist/windows/Prompt Vault/"
curl -L -o target/jre-windows.zip "https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jre/hotspot/normal/eclipse"
unzip -q target/jre-windows.zip -d target/jre-windows && mv target/jre-windows/*/ "target/dist/windows/Prompt Vault/runtime"
cd target/dist/windows && zip -qr "Prompt Vault - Windows.zip" "Prompt Vault"
```

The result, `Prompt Vault - Windows.zip` (about 70 MB), is unzipped on the Windows PC and started by double-clicking `Prompt Vault.exe`. Windows may show "Windows protected your PC" the first time, because the app is not signed with a paid certificate: click **More info**, then **Run anyway**.

**Step by step on Windows with the jar instead** (for someone who has never used Java):

1. Install Java: go to [adoptium.net](https://adoptium.net), download the **Temurin 21 (LTS)** installer for Windows (`.msi`) and run it. On the "Custom Setup" screen, make sure **Set JAVA_HOME variable** and **Associate .jar** are set to be installed.
2. Copy `prompt-vault.jar` anywhere, for example the Desktop.
3. Double-click `prompt-vault.jar`. If double-clicking opens something else, open **Command Prompt**, go to the folder and run:
   ```
   cd %USERPROFILE%\Desktop
   java -jar prompt-vault.jar
   ```
4. The prompts are saved in `%APPDATA%\PromptVault\promptvault.db` on that computer.

**If double-clicking shows "Java Application launch failed"** (or `java -jar` reports `UnsupportedClassVersionError`), the computer's default Java is older than 17. Check with `java -version`. Install Java 21 as above. On a Mac where Java 21 came from Homebrew, register it with macOS once:

```bash
sudo ln -sfn /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk /Library/Java/JavaVirtualMachines/openjdk-21.jdk
```

| System | Supported by the jar |
|---|---|
| Windows (x64) | Yes |
| macOS on Apple Silicon (M1 and later) | Yes |
| Linux (x64, with a desktop) | Yes |
| macOS on Intel | Use `mvn javafx:run` instead (the Intel and Apple Silicon graphics libraries share file names, so only one fits in the jar) |

How it works: Java runs the same compiled code on every system. The only system-specific parts are JavaFX's graphics library and the SQLite driver, which contain native code. SQLite already ships native code for every system, and the `dist` profile in `pom.xml` adds JavaFX's Windows, macOS and Linux versions to the jar. Each computer then loads the version that matches it. The database location, fonts and styles are handled the same way on every system.

When started from the jar, Java prints a harmless "Unsupported JavaFX configuration" note. Java 24 and newer also print one `sun.misc.Unsafe` notice. Neither affects the app.

### Where the data is stored

| OS      | Location                                              |
|---------|-------------------------------------------------------|
| macOS   | `~/Library/Application Support/PromptVault/promptvault.db` |
| Windows | `%APPDATA%\PromptVault\promptvault.db`                |
| Linux   | `~/.local/share/promptvault/promptvault.db`           |

The exact path is shown in **Settings → Database**. To use a different file (for example while testing), set the `PROMPT_VAULT_DB` environment variable to a file path before launching.

## Running the tests

```bash
mvn test
```

There are 54 JUnit tests in two test classes:
- **PromptServiceTest:** the library (creating, validating, searching, updating and deleting prompts), version history (saving, comparing, restoring) and suggestions (word ranking, snippets, `@` files, trigger rules)
- **FileServicesTest:** the Context Builder (folder scanning and exclusions, secret files, earlier exports, Markdown generation, token estimate, export) and Agent Files (installing, every drift state, `.bak` backups that never overwrite each other, stop-syncing)

## Project structure

```
src/main/java/com/promptvault/
├── Main.java                    Starts the app: fonts, database, services, main window
├── model/
│   └── Prompt.java              A saved prompt (and PromptVersion, an earlier version of one)
├── database/
│   └── DatabaseManager.java     SQLite connection, table creation, key/value settings
├── service/
│   ├── PromptService.java       Prompts: CRUD, search, favourites, examples, version history
│   │                            (saving, comparing, restoring) and rule-based suggestions
│   ├── ContextService.java      Folder scanning, exclusions, Markdown building and export
│   └── AgentFileService.java    Writing agent files and detecting drift (with AgentInstall
│                                and AgentTarget, the supported tools)
├── controller/                  One controller per screen
│   ├── MainController.java      Sidebar, navigation, theme switch, shortcuts, status bar
│   ├── DashboardController.java Overview
│   ├── PromptController.java    Prompt Library list and editor
│   ├── VersionController.java   Version History and comparison
│   ├── ContextController.java   Context Builder
│   ├── AgentController.java     Agent Files
│   └── SettingsController.java  Theme, example prompts, data location
└── ui/
    └── Ui.java                  Shared UI code: light/dark theme, dialogs, icons, list rows,
                                 the +/− comparison view, formatting, and SuggestionPopup

src/main/resources/
├── fxml/                        One layout file per screen
├── styles.css                   The whole design system: light and dark colours, layout, components
└── fonts/                       Inter and JetBrains Mono

src/test/java/com/promptvault/service/
├── PromptServiceTest.java
└── FileServicesTest.java

sample-project/                  Demo folder for trying the Context Builder and Agent Files
```

The app has 14 Java files and 25 classes, records and enums in total. Closely related small types (for example `Prompt.PromptVersion` or `AgentFileService.AgentTarget`) live inside the class they belong to, to keep the number of files low. Every list on screen is drawn by one shared helper, `Ui.setRows`, so no screen needs its own list-cell class.

The bundled fonts, [Inter](https://github.com/rsms/inter) and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), are free to use under the SIL Open Font License 1.1.

Database work lives only in the service classes and always uses `PreparedStatement` with try-with-resources. Saving an edited prompt and storing its previous version happen in a single transaction, as do the two steps of a restore.

## Screenshots

| | |
|---|---|
| ![Overview](docs/screenshots/overview-light.png) | ![Library in dark mode](docs/screenshots/library-dark.png) |
| ![Version History](docs/screenshots/history-light.png) | ![Context Builder](docs/screenshots/context-light.png) |
| ![Agent Files](docs/screenshots/agents-drift.png) | ![Suggestions](docs/screenshots/suggestions.png) |
