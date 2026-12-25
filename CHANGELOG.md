<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# intellij-1password Changelog

## [Unreleased]
- Requires a 2026.3 or later IDE
- An unreadable 1Password CLI response no longer puts its content, which can include passwords, into the IDE log
- The item and field lists show names that look like HTML as plain text
- Error popups show `op` messages as plain text
- Fixed the IDE error that the 1Password macro raised in run configurations on 2026.3
- Fixed preview with resolved secrets and password generation with current 1Password CLI versions
- The 1Password macro uses the configured account
- Field lists show field labels, and fields without a reference are skipped. Repeated labels also show the section or field ID
- The item list shows the vault of each item
- Fixed the item list failing with a few hundred items (updated `jettison` to 1.5.8)
- The vault setting is empty by default and searches all vaults. A vault left at the old `Private` default moves to all vaults
- Fixed the deprecated action update thread warning
- Fixed the empty error message when an `op` call times out

## [0.0.10]
- Fixed deprecations in newer versions

## [0.0.9]
- Marked compatible to 2024.1 IDE version

## [0.0.8]
- Add support for latest EAP

## [0.0.7]

## [0.0.6]