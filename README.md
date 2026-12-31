# Dragon Hello — Android Game

Standalone portrait Android arcade prototype with offline virtual coins. This is an original arcade presentation and does not use PG Soft trademarks or proprietary game assets.

## Current implementation

- **Arcade lobby:** three entry points, locally persisted virtual-coin balance, and demo balance reset.
- **Slot machine:** a Canvas-rendered three-reel game with staggered spin/stop animation, six symbols, a 20-coin wager, and local payout settlement.
  - Three 7 symbols: 500 coins.
  - Any other three-of-a-kind: 150 coins.
  - One matching pair: 35 coins.
  - No match: 0 coins.
- **Fishing:** currently a placeholder reward demonstration. No real-time fish scene, cannon controls, projectile simulation, or hit detection yet.
- **Lucky wheel:** currently a placeholder reward demonstration. No wheel graphic, spin animation, or segmented outcome presentation yet.

The slot game is a first playable prototype, not a finished commercial-grade game. Visual polish, audio, accessibility, balancing, and on-device testing remain outstanding.

## Stack

- Kotlin Android host and UI
- C++17 Android NDK core for bounded random outcomes
- Android Canvas and ValueAnimator for the current slot presentation
- Android Gradle Plugin 8.7.3 / Gradle 8.9 / JDK 17
- R8 minification and resource shrinking for release builds

## Security model

This is an offline virtual-coin game. Client-side obfuscation and native code only raise reverse-engineering cost; they cannot prevent a device owner from patching a fully offline APK. Do not use client outcomes as authority for real-money value. A future online economy would require server-authoritative outcomes and account validation, plus Play Integrity verification.

## Build

GitHub Actions builds a debug APK on push. Release signing must be configured with private GitHub Actions secrets; never commit keystores or passwords.
