## Why?

Several bracket-highlighting plugins already exist. However, the leading alternatives come with limitations: one
restricts premium features behind a paywall, and another has struggled with compatibility—breaking with each new IDE release and offering minimal
maintenance.

Colorful Brackets is designed as a reliable, actively maintained open-source alternative that aims to stay compatible with
modern IntelliJ Platform releases while remaining free for all users.

# Colorful Brackets

Colorful Brackets is an IntelliJ Platform plugin that adds depth-based bracket highlighting with a configurable color palette and IDE settings integration.

<!-- Plugin description -->
Colorful Brackets highlights nested brackets using a rotating depth palette so deeply nested structures are easier to scan.

Current foundation features:

- generic nested highlighting for `()`, `{}`, `[]`, and safe `<>` cases
- XML/HTML tag-name depth highlighting
- YAML key depth highlighting
- configurable palette size and per-bracket-type toggles
- language or file-extension opt-out list
- **Tools | Colorful Brackets** settings page
- **Editor | Color Scheme | Colorful Brackets** color controls

This first tranche focuses on a safe, generic implementation that works well in XML and plain-text-like files while leaving room for richer language-aware overlays later.
<!-- Plugin description end -->

## Installation

### From a built ZIP

1. Run `./gradlew buildPlugin`.
2. In the IDE, open **Settings/Preferences | Plugins**.
3. Click **⚙ | Install Plugin from Disk...**.
4. Select the ZIP from `build/distributions/`.

## Development

Useful Gradle tasks:

- `./gradlew test`
- `./gradlew buildPlugin`
- `./gradlew verifyPlugin`

## Releasing

Push a version tag such as `v0.0.2` to trigger `.github/workflows/release.yml`.

The workflow runs `./gradlew clean test buildPlugin`, uploads the built plugin ZIP and `SHA256SUMS.txt` as workflow artifacts, then creates or updates the GitHub release with automatically generated notes grouped by `.github/release.yml`.

## Configuration

After installing the plugin:

- Open **Settings/Preferences | Tools | Colorful Brackets** to enable or disable bracket families, adjust palette size, and list disabled languages.
- Open **Settings/Preferences | Editor | Color Scheme | Colorful Brackets** to customize depth colors.

## Status

This repository now contains the real plugin foundation rather than the stock template scaffold. The highlighting engine intentionally favors predictable, low-risk behavior over aggressive language-specific parsing in this tranche.
