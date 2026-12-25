# Contributing

## Setup
- JDK 25.
- The [1Password CLI](https://developer.1password.com/docs/cli/) 2.4.0 or later, for manual checks only.

## Build and test
| Command | Purpose |
|---|---|
| `./gradlew check` | Run the tests |
| `./gradlew buildPlugin` | Build the plugin ZIP in `build/distributions` |
| `./gradlew verifyPlugin` | Verify the plugin against the IDE |
| `./gradlew runIde` | Start a sandbox IDE with the plugin |

The tests use a fake `op` shell script, so they need no 1Password account.

## Pull requests
- Use [Conventional Commits](https://www.conventionalcommits.org), for example `fix: keep the account setting`.
- Keep one topic per pull request.
- Add or update tests for a behaviour change.
- Add a line under `[Unreleased]` in `CHANGELOG.md` for a user-visible change.
- Never include a real secret or vault name in code, tests, logs or screenshots.
