# Dragon Hello — Android Game

Standalone portrait Android arcade prototype with three offline virtual-coin modes: slot, fish shooter, and lucky wheel.

## Stack
- Kotlin Android host/UI
- C++17 NDK core for performance-sensitive game logic
- Android Gradle Plugin 8.7.3 / Gradle 8.9 / JDK 17
- R8 minification for release builds

## Security model
This is an offline virtual-coin game. Client-side obfuscation and native code only raise reverse-engineering cost; they cannot prevent a device owner from patching a fully offline APK. Do not use client outcomes as authority for real-money value. A future online economy would require server-authoritative outcomes and account validation, plus Play Integrity verification.

## Build
GitHub Actions builds a debug APK on push. Release signing must be configured with private GitHub Actions secrets; never commit keystores or passwords.
