# Dragon Hello — Android Arcade Prototype

A standalone portrait Android arcade game with offline virtual coins. The presentation is original and does not use PG Soft trademarks, proprietary game code, or copied commercial-game UI.

## Current playable modes

### Fish shooter — primary mode
- Real-time portrait underwater arcade scene with a rebuilt deep-ocean backdrop, layered reef silhouettes, and a hard-edged gold-trimmed arcade HUD.
- Nine fish variants sourced from Kenney's CC0 Fish Pack, plus matching hit-outline sprites and an expanded set of layered seaweed, rocks, and bubble sprites.
- Touch-and-hold aiming and automatic cannon fire; shots travel through the scene and use hit-radius collision against live fish.
- Fish have different movement speeds, hit points, sizes, and coin rewards. Larger species take multiple hits and pay more.
- Four cannon power levels; higher power increases shot damage and the coin cost per shot.
- Fish waves become denser as the player's kill count increases.
- Coins are deducted when firing and awarded only when a fish is defeated. Balance persists locally.
- Fixed-size fish, projectile, floating-reward, and particle pools reduce per-frame allocation pressure.
- Fish sprites preserve their source aspect ratio, use subtle motion and depth shadows, and hits emit water-like spark particles; captures trigger a gold particle burst.
- The cannon has a layered steel-and-brass housing, a brief muzzle flash, and projectiles leave short trails to make aiming and firing easier to read.
- A rare treasure fish encounter appears with a gold aura, a 10-hit health bar, and a 300-coin reward.

### Slot machine
- Three-reel Canvas game with staggered spin/stop animation, six symbols, a 20-coin wager, and local payout settlement.
- Three 7 symbols: 500 coins; other three-of-a-kind: 150 coins; pair: 35 coins.

### Lucky wheel
- Still a placeholder reward demonstration. A real wheel graphic, spin animation, and segmented outcome presentation are not implemented yet.

## Art assets and licensing

Fish, hit-outline, and underwater scenery PNGs are from **Kenney — Fish Pack**, licensed under **CC0 1.0 Universal**. Additional 128×128 assets were copied directly from the `Double/` folder of the public mirror. All selected files and the license record are in `app/src/main/assets/fishing/`. See `ASSET_LICENSE.txt` and https://kenney.nl/assets/fish-pack.

## Fish art replacement research

The current Kenney sprites are retained only as a temporary prototype fallback; they are not the final arcade fish art.

- **Polyy.AI — 2D Fish Sprites Pack (CC0 1.0):** 25 rendered fish species, 30 rotation views, 48/64/96 px cells, plus aligned normal and height maps. The pack is 49 MB and uses AI-assisted graphics. Its 25-degree elevated view may not match the game's side-on fish movement, so it must be tested in-game before adoption. https://polyyai.itch.io/2d-fish-sprites-pack
- **Pixor — Fish (CC0):** 3D-derived 32/48/64 px sprite sheets with eight directions and a flop animation, plus GLB/Blender source. This is useful for a lightweight animation prototype, but its pixel-art finish is not the intended final commercial arcade look. https://pixor.art/library/food/fish/
- **Kenney Fish Pack (CC0 1.0):** remains licensed and documented, but its simple cartoon treatment is the reason it is no longer considered suitable as the final main fish set.

Do not describe any candidate as integrated until its actual files have been imported, reviewed at phone resolution, and wired into the runtime renderer.

## Stack

- Kotlin Android host and gameplay
- Android Canvas rendering and frame-synchronised updates
- C++17 Android NDK core for bounded random outcomes
- Android Gradle Plugin 8.7.3 / Gradle 8.9 / JDK 17
- R8 minification and resource shrinking for release builds

## Current limitations / next work

The fish shooter is a playable prototype, not a finished commercial-grade game. This presentation pass improves the underwater depth, cannon silhouette, fish proportions, and HUD, but the current Kenney fish remain simple cartoon sprites and are not yet suitable as the final commercial arcade fish art. The next art pass must replace them with a cohesive set of high-detail, pre-rendered fish sprites and authored swim/death animation. Dedicated capture-net effects, cannon and impact audio, more enemy patterns, the real lucky-wheel game, and device-level performance/touch testing also remain outstanding.

## Security model

This is an offline virtual-coin game. Client-side obfuscation and native code only raise reverse-engineering cost; they cannot prevent a device owner from patching a fully offline APK. Do not use client outcomes as authority for real-money value. A future online economy would require server-authoritative outcomes and account validation, plus Play Integrity verification.

## Build

GitHub Actions builds a debug APK on push. Release signing must be configured with private GitHub Actions secrets; never commit keystores or passwords.
