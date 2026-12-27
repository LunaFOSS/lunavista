# Contributing to Luna Vista

See [Build and verify](README.md#build-and-verify) for the toolchain. Use the Gradle wrapper and keep credentials, local SDK paths, generated previews and build outputs out of source control.

## Changes and checks

Keep changes focused. For UI changes, include the relevant settings and a screenshot when useful. For a rendering issue, include the scene, seed, time, active layers, weather and launcher. Remove private coordinates, notifications and personal paths from reports.

**Preserve battery life and smooth swiping.** Read [AGENTS.md](AGENTS.md) before changing drawing, motion, scheduling, color publication or the editor. Keep the offline defaults and use a single JSON format for saved profiles and backups. Run the automated checks from the project root.

```sh
./gradlew :check :app:assembleDebug :app:assembleRelease
```

The root check runs source hygiene, Android JVM tests and release lint. See [AGENTS.md](AGENTS.md#verify-the-affected-paths) for benchmarks, image comparisons and device tests. Add a regression test for bug fixes. Describe which checks passed and what still needs a device.

The [CI workflow](.github/workflows/ci.yml) runs on pushes, pull requests and manual dispatches. It downloads the large Robolectric runtimes into a cache and verifies them against [pinned hashes](.github/scripts/robolectric.sha256) before use. If the supported test SDKs change, update the inventory and verify the upstream artifacts. To reproduce the CI dependency setup on Linux, use a fresh cache directory.

```sh
bash .github/scripts/test-ci.sh
export LUNA_ROBOLECTRIC_DIR="$(mktemp -d)"
bash .github/scripts/prepare-robolectric.sh "$LUNA_ROBOLECTRIC_DIR"
bash .github/scripts/ci-gradle.sh :check :app:assembleDebug :app:assembleRelease
```

The CI wrapper retries transient dependency failures with another Maven Central endpoint. A failed test, lint error or unavailable version still fails the build. Direct Gradle commands keep their usual repository settings when the CI variables are unset.

## Release signing

Without credentials, `./gradlew :app:assembleRelease` produces `app/build/outputs/apk/release/app-release-unsigned.apk`. Local preview builds use `-PsignReleaseWithDebugKey=true`. Distribute only APKs signed with the intended release certificate.

To test the distribution signing path with an existing keystore, run [build-release.sh](build-release.sh) from a trusted checkout. This local command builds an APK and has no GitHub steps.

```sh
./build-release.sh /path/to/lunavista-release.jks lunavista
```

The helper prompts for missing passwords without echoing them. You can also supply `LUNA_KEYSTORE_FILE`, `LUNA_KEYSTORE_PASSWORD`, `LUNA_KEY_ALIAS` and `LUNA_KEY_PASSWORD` through the environment and run `./gradlew :app:assembleRelease`. Gradle rejects incomplete credentials and conflicting signing modes. Both signing paths write `app/build/outputs/apk/release/app-release.apk`.

Keep the matching `app/build/outputs/mapping/release/mapping.txt` with every distributed APK. A later build can produce a different R8 mapping.

## GitHub releases

### One-time setup

1. Set up the repository at `LunaFOSS/lunavista` with GitHub Actions enabled. Allow the pinned checkout, Java, Android, cache and artifact actions used in the workflows. Ordinary verification requires read access. The release job requests Actions read and Contents write for its temporary GitHub token. No personal access token is required by the workflow.
2. Restrict who can push release tags and modify workflows. Review the source before tagging. Anyone who can change trusted workflows may be able to use their secrets.
3. Choose a dedicated Luna Vista signing key. If an official build already exists, keep its original signing identity. Otherwise, generate a key once on a trusted machine in a private location outside the checkout. The following Linux example prompts for the passwords and certificate details. The certificate is public, so use appropriate subject information.

```sh
umask 077
mkdir -p "$HOME/.local/share/lunavista-signing"
keystore="$HOME/.local/share/lunavista-signing/lunavista-release.jks"
keytool -genkeypair -v -storetype JKS -keystore "$keystore" \
  -alias lunavista -keyalg RSA -keysize 4096 -validity 10000
keytool -list -v -keystore "$keystore" -alias lunavista
```

Record the certificate's SHA-256 fingerprint separately for comparison with every draft. Back up the keystore, alias and both passwords securely. A lost key can prevent future direct APK updates. Keep the key and passwords out of Git, logs and chat. See [Android app signing](https://developer.android.com/studio/publish/app-signing).

### Repository secrets

In **Settings → Secrets and variables → Actions**, create four **repository secrets** for Luna Vista. These are the same names as Luna Explorer uses. Set the values for Vista's own key.

| Secret | Value |
| --- | --- |
| `LUNA_KEYSTORE_BASE64` | Base64 encoding of the complete binary keystore |
| `LUNA_KEYSTORE_PASSWORD` | Keystore password |
| `LUNA_KEY_ALIAS` | Key alias, `lunavista` in the example |
| `LUNA_KEY_PASSWORD` | Private key password. Supply the store password here too if you chose the same one. |

Alternatively, run these commands in the same shell with an authenticated GitHub CLI once the repository exists. The first command sends the encoded file directly to GitHub. The remaining commands prompt for values.

```sh
base64 < "$keystore" | gh secret set LUNA_KEYSTORE_BASE64 --repo LunaFOSS/lunavista
gh secret set LUNA_KEYSTORE_PASSWORD --repo LunaFOSS/lunavista
gh secret set LUNA_KEY_ALIAS --repo LunaFOSS/lunavista
gh secret set LUNA_KEY_PASSWORD --repo LunaFOSS/lunavista
gh secret list --repo LunaFOSS/lunavista
```

Base64 is an encoding. Keep it as private as the keystore. `LUNA_KEYSTORE_FILE` is a local file path and the signing job supplies its own temporary path. See [GitHub Actions secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets).

Optionally set the Actions repository variable `LUNA_CERT_SHA256` to the independently recorded SHA-256 fingerprint of this app’s signing certificate. Use hex digits with or without colons. When set, the job stops before signing if the certificate differs.

### Preparing a draft

1. Choose the version in `app/build.gradle.kts`. Increase `versionCode` and use a three-part `versionName`, optionally followed by a prerelease suffix such as `-rc.1`.
2. Review the source, notices, version and release notes. Push the reviewed commit to the intended repository and check **Build and test → Verify**. Branches and pull requests never enter the signing job.
3. Only when ready to create a GitHub draft, push an annotated tag named `v<versionName>` for that exact commit. For example, version `1.0.0` would use `v1.0.0`. The tag is visible independently of the draft.

The verifier queues builds by commit and can reuse a successful, unexpired unsigned artifact from the same repository and SHA. Pull request artifacts are ineligible. If a previous verification failed, investigate and rerun it. If no eligible artifact remains, CI builds a new one.

The [release workflow](.github/workflows/release.yml) runs only through CI for a version tag in `LunaFOSS/lunavista`. It downloads the verified APK, metadata, source SHA and mapping without checking out or rebuilding the source. It checks the commit, package, version, alignment and unsigned input before signing. The signing step reconstructs the keystore temporarily, verifies the APK against its certificate and removes the key. It rechecks the tag before creating a [draft release](https://cli.github.com/manual/gh_release_create). Prerelease versions are marked as such.

| Draft asset | Purpose |
| --- | --- |
| `LunaVista-<version>.apk` | Optimized, signed installer |
| `LunaVista-<version>.apk.sha256` | SHA-256 checksum of the installer |
| `LunaVista-<version>-mapping.txt` | R8 mapping for crash reports |
| `LunaVista-<version>-signing-certificate.txt` | APK verification results and certificate fingerprints |

### Before publishing

Download the files, verify the checksum with `sha256sum -c LunaVista-<version>.apk.sha256` after substituting the version, and use Android Build Tools' `apksigner verify --verbose --print-certs` on the APK. Compare the SHA-256 certificate fingerprint with your offline record. Test the signed APK on a device, including an update from the last official release when available. Check Recents, heavy weather, home-screen swipes and restoring profiles.

Replace the generated notes with a concise description of user-visible changes, upgrade considerations and known limitations. Include matching source links as described below. Publishing is a separate manual action. The workflow leaves existing releases and drafts untouched, including after a forced tag update. For an interrupted upload, recover the files from the `signed-release-v<versionName>` Actions artifact and review the unfinished draft. Use a new version for changes to an already published release.

## Licensing

Contributions are under [GPL-3.0-only](LICENSE). Preserve third-party licenses and update the [dependency inventory](THIRD_PARTY_NOTICES.md) when changing dependencies. For a distributed APK, provide clear access to its matching corresponding source, including the build scripts and required dependency sources. Review the tagged source and [GNU GPL section 6](https://www.gnu.org/licenses/gpl-3.0.html#section6) before publishing.

<!-- luna-tools begin -->
## Shared maintenance

This checkout builds independently. You can propose changes here without a second checkout.
The LunaFOSS maintainers sync the Gradle and Robolectric CI helpers, their download tests,
the APK checker and the Dependabot configuration from `luna-tools`. Run
`bash .github/scripts/test-ci.sh` after editing the scripts.

When updating dependencies, review licenses, notices and the final APK permissions.
After building the unsigned release with `ANDROID_HOME` set, run
`python3 .github/scripts/check-apk.py app/build/outputs/apk/release/app-release-unsigned.apk`.
Explain any permission change in the pull request and update `.github/apk-policy.json`
only after verifying why the installed app needs it.
<!-- luna-tools end -->
