\<!--
NEXCODE
Your code. Your environment.
\-->

\<h1 align="center">
&#x20; \<br>
&#x20; \<b>⚡ NEXCODE\</b>
&#x20; \<br>
\</h1>

\<h3 align="center">   Your code. Your environment. \</h3>

\<p align="center">   A professional mobile Integrated Development Environment (IDE)   designed specifically for Android smartphones. \</p>

\<p align="center">   \<img src="[https://img.shields.io/badge/Platform-Android-1689E8?logo=android&logoColor=white](https://img.shields.io/badge/Platform-Android-1689E8?logo=android\&logoColor=white)" alt="Android">   \<img src="[https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin\&logoColor=white)" alt="Kotlin">   \<img src="[https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4)" alt="Jetpack Compose">   \<img src="[https://img.shields.io/badge/Minimum%20SDK-26-35A9FF](https://img.shields.io/badge/Minimum%20SDK-26-35A9FF)" alt="Minimum SDK">   \<img src="[https://img.shields.io/badge/Status-In%20Development-orange](https://img.shields.io/badge/Status-In%20Development-orange)" alt="Development"> \</p>

\<p align="center">
&#x20; \<a href="#about">About\</a> •
&#x20; \<a href="#features">Features\</a> •
&#x20; \<a href="#compatibility">Compatibility\</a> •
&#x20; \<a href="#download">Download\</a> •
&#x20; \<a href="#installation">Installation\</a> •
&#x20; \<a href="#architecture">Architecture\</a> •
&#x20; \<a href="#roadmap">Roadmap\</a> •
&#x20; \<a href="#contribute">Support\</a>
\</p>

---

## About

**NEXCODE** is a mobile Integrated Development Environment (IDE) designed to bring a professional programming experience to Android devices.

Inspired by the organization and workflow of modern development environments such as Visual Studio Code, NEXCODE introduces its own interface, architecture and mobile-first experience.

The project aims to transform Android smartphones into portable development environments where users can manage projects, edit source code and access programming tools.

### Our philosophy

- Local-first functionality.
- No advertisements.
- No mandatory subscriptions.
- No mandatory accounts for local editing.
- No artificial feature restrictions.
- Privacy-focused file management.
- Modular and maintainable architecture.
- Professional mobile development experience.

## Features

NEXCODE is being developed with the following capabilities:

| Module      | Description                            |
| ----------- | -------------------------------------- |
| WORKSPACE   | Project and file explorer.             |
| CODE EDITOR | Specialized source code editing.       |
| TERMINAL    | Integrated console adapted to Android. |
| EXTENSIONS  | Modular extension architecture.        |
| SETTINGS    | Editor and application customization.  |

### Code Editor

- Syntax highlighting.
- Line numbering.
- Multiple document tabs.
- Code selection and editing.
- Undo and redo.
- Find and replace.
- Automatic indentation.
- Font customization.
- Current line highlighting.

### Workspace

- Create and manage projects.
- Browse files and directories.
- Create, rename and delete files.
- Organize project structures.
- Open existing folders.
- Manage recent documents.

### Integrated Tools

- Integrated terminal.
- Global project search.
- Document management.
- Extension architecture.
- Customizable editor preferences.

*Features are being implemented progressively. Availability depends on the development stage of each module.*

## Compatibility

NEXCODE is designed for Android smartphones.

| Requirement             | Specification       |
| ----------------------- | ------------------- |
| Platform                | Android             |
| Minimum Android version | Android 8.0 Oreo    |
| Minimum SDK             | API 26              |
| Development language    | Kotlin              |
| UI Framework            | Jetpack Compose     |
| Application type        | Native Android      |
| Target devices          | Android smartphones |

### Recommended requirements

- Android 8.0 or newer.
- Available internal storage.
- Sufficient RAM for working with larger projects.
- Internet connection when downloading external tools or dependencies.

Local file editing and management are designed to work without an Internet connection.

Compatibility should be verified on physical devices before each release.

## Download

Get NEXCODE from the official GitHub Releases page.

\<p align="center">
&#x20; \<a href="../../releases">
&#x20;   \<img src="[https://img.shields.io/badge/Download-NEXCODE%20APK-1689E8?style=for-the-badge&logo=android&logoColor=white](https://img.shields.io/badge/Download-NEXCODE%20APK-1689E8?style=for-the-badge\&logo=android\&logoColor=white)" alt="Download NEXCODE">
&#x20; \</a>
\</p>

**Latest version:** Check the Releases section for the most recent available version.

All official APK releases will be published through this repository.

## Installation

Installing NEXCODE is simple. You do not need Android Studio, a computer or programming knowledge.

### Step 1 — Download

1. Visit the official [NEXCODE Releases](../../releases) page.
2. Select the latest available version.
3. Download the `.apk` file to your Android device.

### Step 2 — Install

1. Open your phone's Downloads folder.
2. Locate the downloaded NEXCODE APK.
3. Tap the file to start installation.
4. If Android requests permission, allow installation from that source.
5. Complete the installation process.

### Step 3 — Launch

1. Find the NEXCODE icon on your device.
2. Open the application.
3. Explore the development environment.
4. Start creating and managing your projects.

\<p align="center">
&#x20; \<b>You're ready to code!\</b>
\</p>

> Always download NEXCODE from its official GitHub repository.

## Technologies

NEXCODE is built using modern Android development technologies.

| Technology      | Purpose                   |
| --------------- | ------------------------- |
| Kotlin          | Main programming language |
| Jetpack Compose | User interface            |
| Android Studio  | Development environment   |
| Gradle          | Build system              |
| DataStore       | Preference storage        |
| Coroutines      | Asynchronous operations   |
| StateFlow       | Reactive state management |

## Architecture

NEXCODE follows a modular architecture designed for scalability and maintainability.

```text
NEXCODE/
│
├── app/
│
├── core/
│
├── feature/
│
├── gradle/
│
├── .gitignore
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
└── settings.gradle.kts
```

The planned architecture separates the following responsibilities:

- APP — Application entry point and configuration.
- CORE-UI — Shared interface components.
- CORE-STORAGE — File operations and storage.
- CORE-MODEL — Shared data models.
- FEATURE-WORKSPACE — Project explorer.
- FEATURE-EDITOR — Code editing engine.
- FEATURE-TERMINAL — Integrated console.
- FEATURE-EXTENSIONS — Extension management.
- FEATURE-SETTINGS — Application preferences.

## Roadmap

NEXCODE is developed progressively through different development phases.

- [x] GitHub repository created.
- [x] Initial project structure created.
- [ ] Phase 1 — Foundation.
- [ ] Phase 2 — Workspace.
- [ ] Phase 3 — Code Editor.
- [ ] Phase 4 — Document Manager.
- [ ] Phase 5 — Global Search.
- [ ] Phase 6 — Terminal.
- [ ] Phase 7 — Extensions.
- [ ] Phase 8 — Testing and Optimization.
- [ ] APK Release and Distribution.

The roadmap will be updated as development progresses.

## Privacy & Security

Privacy and security are important principles of NEXCODE.

- No unauthorized transmission of source code.
- No unnecessary account requirements.
- Respect for Android storage permissions.
- Secure local document management.
- No unnecessary collection of personal information.
- No execution with elevated privileges.

## Contribute

NEXCODE is an independent project that aims to make programming more accessible on Android.

If you like the project, there are several ways you can help us grow.

### Support NEXCODE

- ⭐ **Star this repository:** Give NEXCODE a star to help more developers discover the project.
- Share the project with your friends and programming communities.
- Report bugs and technical issues.
- Suggest new features and improvements.
- Contribute code and help improve the project.

Every star, suggestion and contribution makes a difference.

\<p align="center">
&#x20; \<b>If you believe in NEXCODE, please consider giving this repository a ⭐ Star!\</b>
\</p>

Thank you for supporting independent development and being part of the NEXCODE community.

## License

The project license will be specified when the licensing decision is finalized.

---

\<h2 align="center">   ⚡ NEXCODE \</h2>

\<p align="center">   \<b>Your code. Your environment.\</b>   \<br>   Code anywhere. Build everywhere. \</p>
