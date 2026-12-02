# RonIDE

**RonIDE** is a full-featured Android code editor, mobile IDE, GitHub client, and embedded Termux Linux development environment built with Kotlin and Jetpack Compose.

## Features

- **Code Editor (40+ Languages)**: Syntax highlighting, multi-tab editing, Emmet expansion, undo/redo, search & replace, customizable monospace fonts (JetBrains Mono, Roboto Mono, System Mono), and multiple IDE themes.
- **Embedded Termux Linux Environment**: Full upstream `termux/termux-app` integration (`:terminal-emulator`, `:terminal-view`, `:termux-shared`, `:termux-app`) with native PTY (`libtermux.so`), bundled multi-ABI bootstrap (`libtermux-bootstrap.so`), bottom split terminal, full-screen terminal, extra keys bar, and native Termux Activity support.
- **Extensions & Languages Manager**: Install compilers and runtimes (`python`, `clang`, `nodejs`, `openjdk`, `golang`, `rust`, `php`, `ruby`, `lua`, `git`, etc.) directly from the drawer UI via Termux `pkg` / `apt`, with automatic install prompts when running a file whose runtime is not yet installed.
- **Live Web & Markdown Preview**: Instant in-app preview for HTML, CSS, JavaScript, and Markdown projects.
- **GitHub Hub & Workflows**: Multi-account GitHub sign-in, repository browser, clone/commit/push, and GitHub Actions workflow monitoring.
- **Optional Cloud Code Runner**: Secondary Wandbox cloud compiler fallback (disabled by default in Settings; local Termux execution is primary).
- **Local File History**: Track and restore local file revisions safely.

## Project Structure

```text
RonIDE/
├── app/                   # Main Jetpack Compose IDE application (com.ron.ide)
├── terminal-emulator/     # Termux terminal emulator & native libtermux.so PTY
├── terminal-view/         # Termux TerminalView Android UI component
├── termux-shared/         # Termux shared utilities & shell environment client
├── termux-app/            # Termux app module & multi-ABI libtermux-bootstrap.so
└── .github/workflows/     # GitHub Actions CI/CD workflow for APK build & release
```

## Requirements

- **Android**: `minSdk 24`, `targetSdk 36`, `compileSdk 36.1`
- **Java**: JDK 21
- **Gradle**: 9.3.1 (via wrapper `./gradlew`)

## Building Locally

1. Decode the debug keystore (if `debug.keystore` does not already exist):
   ```bash
   base64 --decode debug.keystore.base64 > debug.keystore
   ```
2. Build the debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output: `app/build/outputs/apk/debug/app-debug.apk`
3. Build a signed release APK:
   ```bash
   export KEYSTORE_PATH=/path/to/my-upload-key.jks
   export STORE_PASSWORD=your_store_password
   export KEY_PASSWORD=your_key_password
   ./gradlew :app:assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`

## GitHub Actions APK Build & Release

The workflow at `.github/workflows/build-and-release.yml` runs on `ubuntu-latest` using system Gradle 9.3.1 with Gradle build/configuration caching and Android SDK caching for fast incremental builds, compiling both release and debug APKs and publishing GitHub Releases automatically.

### Trigger a Release

- **By Git Tag** (recommended):
  ```bash
  git tag v1.0.0
  git push origin v1.0.0
  ```
- **Manually from GitHub**:
  Open **Actions -> Build APK & Release -> Run workflow**, optionally set a tag name and release title, keep **Publish a GitHub Release** checked, and click **Run workflow**.

Every run attaches `RonIDE-<tag>-release.apk`, `RonIDE-<tag>-debug.apk`, and `SHA256SUMS.txt` as workflow artifacts and (for tags or manual releases) to the GitHub Release.

### Production Release Signing (Optional GitHub Secrets)

By default, CI generates a temporary signing key so builds succeed immediately on any repository. To sign releases with your own persistent upload keystore (`alias: upload`), add these repository secrets under **Settings -> Secrets and variables -> Actions**:

| Secret | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded `.jks` keystore (`base64 -w 0 my-upload-key.jks`) |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for the `upload` alias |

## Credits

- Embedded terminal and Linux bootstrap modules are based on [Termux (`termux/termux-app`)](https://github.com/termux/termux-app).
