
<!--
NEXCODE
Your code. Your environment.
-->

<p align="center">
  <img src="./core/assets/logo.png" width="200" alt="NEXCODE Logo">
</p>

<h1 align="center">
  <br>
  <b>NEXCODE</b>
  <br>
</h1>

<h3 align="center">Your code. Your environment.</h3>

<h4 align="center">
  A professional Integrated Development Environment (IDE),
  designed specifically for Android devices.
  <br>
  Built with Kotlin and Jetpack Compose.
</h4>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-1689E8?logo=android&logoColor=white" alt="Android">
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Minimum%20SDK-26-35A9FF" alt="Minimum SDK">
  <img src="https://img.shields.io/badge/Version-0.3.0-1689E8" alt="Version">
  <img src="https://img.shields.io/badge/Status-In%20Development-orange" alt="In Development">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Roadmap-6%2F8%20Phases-3FB950" alt="Development Progress">
  <img src="https://img.shields.io/badge/Release-Early%20Access-35A9FF" alt="Early Access">
  <img src="https://img.shields.io/badge/Root-Not%20Required-3FB950" alt="Root Not Required">
</p>

<p align="center">
  <a href="#about">About</a> |
  <a href="#features">Features</a> |
  <a href="#compatibility">Compatibility</a> |
  <a href="#downloads">Downloads</a> |
  <a href="#installation">Installation</a> |
  <a href="#technologies">Technologies</a> |
  <a href="#roadmap">Roadmap</a> |
  <a href="#privacy--security">Privacy & Security</a> |
  <a href="#contributions">Contributions</a> |
  <a href="#license">License</a>
</p>

---

## About

**NEXCODE** is a mobile Integrated Development Environment (IDE) designed to provide a professional coding experience directly on Android devices.

Inspired by the organization and workflow of modern development environments such as Visual Studio Code, NEXCODE aims to deliver its own interface, a modular architecture, and an experience optimized for mobile devices.

The goal of this project is to transform Android smartphones into portable development environments where users can manage projects, edit source code, search across workspaces, recover unsaved documents, and execute real shell commands without requiring a desktop computer.

With version **0.3.0**, NEXCODE introduces advanced document management, professional search and replace capabilities, and a real integrated terminal powered by native Android technologies.

NEXCODE continues to evolve toward a complete and extensible mobile development environment.

### Our Philosophy

- Local-first functionality.
- No advertisements.
- No mandatory subscriptions.
- No mandatory accounts for local editing.
- No artificial feature restrictions.
- Private file management.
- Modular and maintainable architecture.
- Professional mobile coding experience.
- Developer freedom and control.
- Real functionality instead of simulated development tools.

## Features

NEXCODE is organized into five main development areas, supported by integrated document management, search, execution, and recovery systems.

### WORKSPACE

- Create and manage projects.
- Explore files and directories.
- Create files and folders.
- Rename and delete documents.
- Copy and move files.
- Open existing projects.
- Manage recent projects and documents.
- Access supported shared device storage.
- Manage projects within the application sandbox.
- Navigate directly to files from workspace search results.
- Integration with the editor and terminal.

### CODE EDITOR

- Syntax highlighting.
- Line numbering.
- Multiple document tabs.
- Code selection and editing.
- Undo and redo.
- Automatic indentation.
- Current line highlighting.
- Horizontal and vertical scrolling.
- Quick-access programming symbols.
- Unsaved changes indicators.
- Integrated Terminal and Problems panels.
- Expandable and collapsible editor panels.
- Smart RUN functionality.
- Preview support for supported document formats.
- JSON validation and problem navigation.
- Runtime availability detection.

#### Advanced Document Management

- Save.
- Save As.
- Save All.
- Close individual documents.
- Close multiple documents.
- Close other documents.
- Unsaved changes detection.
- Save and discard confirmation dialogs.
- Protection against accidental loss of unsaved work.
- Automatic local recovery snapshots.
- Individual and multiple document recovery.
- Recovery of unsaved documents after unexpected interruptions.
- Safe handling of document save failures.

#### Search & Replace

- Find in File.
- Replace and Replace All.
- Workspace-wide search.
- Workspace-wide replacement.
- Replacement preview and confirmation.
- Match Case.
- Match Whole Word.
- Regular expression support.
- File inclusion and exclusion filters.
- Search result highlighting.
- Match navigation.
- Search across unsaved editor buffers.
- Integration with Undo and Redo.
- Background workspace search.
- Search cancellation.
- Protection against unintended file modifications.

### TERMINAL

NEXCODE includes a real integrated terminal powered by a native Android shell and a PTY implementation.

The terminal executes actual shell commands using the system environment rather than simulating command execution.

- Native Android shell execution.
- Real pseudo-terminal (PTY) implementation.
- Android NDK and JNI integration.
- Interactive command execution.
- Real-time process output.
- Multiple independent terminal sessions.
- Terminal session creation and selection.
- Session renaming, restarting, and closing.
- Command history.
- Scrollback support.
- ANSI color support.
- UTF-8 character support.
- Shell pipes and redirections.
- Environment variable support.
- Process exit code handling.
- Process interruption through Stop and CTRL+C.
- CTRL and ALT modifier keys.
- Quick-access terminal symbols and special keys.
- Text selection and multiline paste.
- Workspace working directory integration.
- Shared terminal sessions between the editor panel and the dedicated Terminal section.
- Expandable and collapsible terminal panel.
- Runtime availability detection.
- No root access required.

#### Runtime Availability

The integrated terminal currently supports the native Android shell and compatible system utilities available on the device.

Additional programming runtimes and development tools, including Python, Node.js, Bash, and Git, are not bundled with the current release.

Future runtime integrations will be developed as part of the extension system.

### EXTENSIONS

*Planned — Phase 7.*

NEXCODE aims to provide its own modular extension ecosystem to expand the capabilities of the development environment.

Planned capabilities include:

- Modular extension architecture.
- Extension installation and management.
- Extension activation and deactivation.
- Programming language support.
- Code formatters.
- Development tools.
- Runtime integrations.
- Custom themes.
- Code snippets.
- Additional IDE integrations.
- Extension compatibility management.

The extension system is currently under development planning and is not yet available as a functional extension ecosystem.

### SETTINGS

- NEXCODE Blue Dark Theme.
- Light theme.
- Application metadata.
- Application version information.
- Minimum SDK information.
- Storage access diagnostics.
- Android storage permission management.
- Official GitHub repository integration.
- Direct access to source code, releases, and project development.

Settings is organized into the following categories:

- Appearance.
- Editor.
- Files.
- Terminal.
- General.

Additional editor, file, terminal, and appearance preferences will be implemented progressively.

*Features are developed and verified progressively. Planned capabilities are not necessarily available in the current release.*

## Compatibility

NEXCODE is designed to run on Android smartphones.

| Requirement | Specification |
|---|---|
| Platform | Android |
| Minimum Version | Android 8.0 Oreo |
| Minimum SDK | API 26 |
| Language | Kotlin |
| UI Framework | Jetpack Compose |
| Package Name | com.nexcode.ide |
| Application Type | Native Android |
| Current Version | 0.3.0 |
| Release Type | Early Access |
| Root Access | Not Required |

### Recommended Requirements

- Android 8.0 or higher.
- Available internal storage.
- Sufficient RAM for larger projects.
- Internet connection for downloading releases or accessing external resources.

Local editing, document management, workspace search, and supported terminal operations are designed to work without an Internet connection.

Terminal capabilities may vary depending on the Android version, device environment, available system utilities, and storage permissions.

## Downloads

You can download NEXCODE from the official GitHub Releases section.

<p align="center">
  <a href="../../releases">
    <img src="https://img.shields.io/badge/Download-NEXCODE%20APK-1689E8?style=for-the-badge&logo=android&logoColor=white" alt="Download NEXCODE">
  </a>
</p>

<p align="center">
  <a href="../../releases/latest">
    <img src="https://img.shields.io/github/v/release/raasenxio/NexCode?label=Latest%20Release&color=1689E8" alt="Latest Release">
  </a>
  <img src="https://img.shields.io/github/downloads/raasenxio/NexCode/total?label=Downloads&color=3FB950" alt="Total Downloads">
</p>

Visit the Releases section to find the latest available APK, release notes, and previous versions.

Each release includes its corresponding version number and information about new features, improvements, and current limitations.

NEXCODE is currently distributed as an Early Access application.

## Installation

NEXCODE can be installed directly on an Android device. You do not need Android Studio to install the APK.

### Step 1 — Download

1. Visit the official <a href="../../releases">NEXCODE Releases</a> page.
2. Select the latest available version.
3. Download the file with the `.apk` extension.

### Step 2 — Install

1. Open the Downloads folder on your Android device.
2. Find the NEXCODE APK file.
3. Tap the file.
4. If Android asks, allow installation from that source.
5. Confirm the installation.

### Step 3 — Launch

1. Find the NEXCODE icon on your device.
2. Open the application.
3. Complete the initial storage permission setup.
4. Explore the development environment.
5. Start creating and managing your projects.

### Step 4 — Start Coding

1. Create or open a project from the Files section.
2. Open a source code file in the editor.
3. Edit, search, and manage your documents.
4. Save your changes.
5. Use the integrated terminal to execute supported shell commands.

<p align="center">
  <b>Everything is ready for you to start coding!</b>
</p>

> Download NEXCODE only from its official GitHub repository.

## Technologies

| Technology | Purpose |
|---|---|
| Kotlin | Main programming language |
| Jetpack Compose | User interface development |
| Material 3 | User interface components |
| Android Studio | Development environment |
| Gradle | Build system |
| Android NDK | Native terminal implementation |
| JNI | Kotlin and native code integration |
| C | Native PTY and process management |
| PTY | Interactive terminal communication |
| Termux Terminal Components | Terminal emulation and rendering |
| RE2/J | Regular expression search |
| Coroutines | Asynchronous task execution |
| StateFlow | Reactive state management |
| Android Storage APIs | Local file and workspace management |

NEXCODE follows a modular architecture designed to support maintainability, scalability, and future extension capabilities.

## Roadmap

NEXCODE is being developed through eight progressive phases.

- [x] GitHub repository creation.
- [x] Initial project structure.
- [x] Phase 1 — Foundation.
- [x] Phase 2 — Workspace.
- [x] Phase 3 — Code Editor.
- [x] Phase 4 — Advanced Document Management.
- [x] Phase 5 — Search & Replace.
- [x] Phase 6 — Integrated Terminal.
- [ ] Phase 7 — Extension System.
- [ ] Phase 8 — Testing, optimization, and APK distribution.

<p align="center">
  <img src="https://img.shields.io/badge/Development%20Progress-75%25-1689E8?style=for-the-badge" alt="Development Progress">
</p>

| Phase | Development Area | Status |
|---|---|---|
| 01 | Foundation | Completed |
| 02 | Workspace | Completed |
| 03 | Code Editor | Completed |
| 04 | Advanced Document Management | Completed |
| 05 | Search & Replace | Completed |
| 06 | Integrated Terminal | Completed |
| 07 | Extension System | Planned |
| 08 | Testing, Optimization & Distribution | Planned |

**Current development progress: 6 of 8 phases completed.**

The progress percentage represents the number of completed roadmap phases, not the total estimated development effort.

### What's Next?

The next major development phase is:

**Phase 7 — Extension System**

This phase will focus on establishing an extensible architecture for programming language support, runtime integrations, development tools, themes, snippets, and additional IDE capabilities.

The roadmap will be updated as development progresses and each feature is verified.

## Privacy & Security

NEXCODE considers privacy and security fundamental principles of the project.

- No unauthorized transmission of source code.
- No mandatory accounts for local editing.
- Respect for Android storage permissions.
- Local-first document and workspace management.
- Local storage of document recovery snapshots.
- No unnecessary collection of personal information.
- No advertisements.
- No mandatory subscriptions.
- No execution with elevated privileges.
- No root access required.
- User-controlled document modifications.
- Explicit confirmation for destructive document operations.
- Explicit user interaction before opening external repository links.

The integrated terminal operates within the permissions and security restrictions of the Android application environment.

Users remain responsible for the shell commands they execute and the files they modify.

NEXCODE does not attempt to bypass Android security restrictions or protected application directories.

## Contributions

NEXCODE is an independent project created with the goal of providing a professional programming environment for Android.

If you like this project and want to help it grow, you can support it in different ways:

- ⭐ **Star the repository:** Help more developers discover NEXCODE.
- Share the project with friends and programming communities.
- Report bugs and technical issues.
- Suggest new features and improvements.
- Test available releases on different Android devices.
- Contribute code and collaborate on development.

Every star, suggestion, and contribution makes a difference.

<p align="center">
  <a href="https://github.com/raasenxio/NexCode/stargazers">
    <img src="https://img.shields.io/github/stars/raasenxio/NexCode?style=for-the-badge&logo=github&color=1689E8" alt="GitHub Stars">
  </a>
  <a href="https://github.com/raasenxio/NexCode/issues">
    <img src="https://img.shields.io/badge/Report-an%20Issue-35A9FF?style=for-the-badge&logo=github" alt="Report an Issue">
  </a>
</p>

<p align="center">
  <b>Enjoying NEXCODE? Please consider giving this repository a ⭐!</b>
  <br>
  Your support helps drive the continued development of this project.
</p>

Thank you for being part of the NEXCODE community!

## License

The project's license will be specified once the appropriate licensing decision has been made.

Third-party components included in NEXCODE remain subject to their respective licenses.

### Third-Party Components

NEXCODE incorporates third-party technologies and components, including:

- Termux Terminal Emulator and Terminal View — Apache License 2.0.
- Primer Octicons — MIT License.
- RE2/J — BSD 3-Clause License.

Applicable third-party copyright notices and license requirements must be preserved.

---

<p align="center">
  <img src="./core/assets/logo.png" width="80" alt="NEXCODE Logo">
</p>

<h3 align="center">NEXCODE</h3>

<p align="center">
  <b>Your code. Your environment.</b>
  <br><br>
  Built for developers. Designed for Android.
  <br>
  An independent mobile development environment.
</p>

<p align="center">
  <a href="https://github.com/raasenxio/NexCode">Repository</a> •
  <a href="https://github.com/raasenxio/NexCode/releases">Releases</a> •
  <a href="https://github.com/raasenxio/NexCode/issues">Issues</a>
</p>
