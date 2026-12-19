# Contributing to KC Player

Thank you for helping improve KC Player!

## How to Report a Bug

1. Check existing [GitHub Issues](https://github.com/sujeetg563/KC-Player/issues) first to make sure the bug hasn't already been reported.
2. Open a new issue using the [Bug Report template](https://github.com/sujeetg563/KC-Player/issues/new/choose).
3. Include your **KC Player version**, **Android version**, **device model**, and steps to reproduce.

## How to Suggest a Feature

Open a new issue using the [Feature Request template](https://github.com/sujeetg563/KC-Player/issues/new/choose) and describe what problem it solves and how it should work.

## How to Submit a Pull Request

1. Fork this repository and create a new branch from `main` (e.g., `fix/playlist-next-item`).
2. Keep changes focused and small — avoid modifying unrelated files.
3. Never commit secrets, `.env`, or keystore files (`*.jks`, `*.keystore`).
4. Verify your changes build and pass tests locally:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
5. Open a Pull Request describing **what** changed and **why**.

## License

By contributing, you agree that your contributions will be licensed under the same **GPL-3.0** license as this project.
