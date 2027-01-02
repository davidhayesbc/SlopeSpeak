# Build and release

- GitHub Actions: [Android CI and preview release](https://github.com/davidhayesbc/SlopeSpeak/actions/workflows/android.yml).
- [Releases](https://github.com/davidhayesbc/SlopeSpeak/releases) will contain a versioned signed APK, checksum and build metadata after a successful main-branch build.
- PRs and main pushes run JVM tests, lint, packaging and offline emulator UI tests. Gradle dependencies and wrapper distributions are cached. A temporary debug APK is a CI artifact only, not a drop-in upgrade to a persistently signed preview.
- A successful main push automatically signs the same build that passed tests, verifies package/version/certificate, installs and launches the signed APK on a disposable emulator, then publishes a prerelease. One workflow run performs verification and publication, rather than rebuilding the same commit in a second run. PRs never sign or publish. Older superseded PR runs are canceled; main runs are serialized. A manual dispatch defaults to verification only; use publish=true on trusted main solely when intentionally requesting a replacement release run, not after every successful push. The signing job fails closed without a persistent key and expected certificate. No release is silently overwritten.

## Configure a dedicated preview keystore once

Do not reuse WLCF or CocktAIls signing keys. Keep the private PKCS12 file outside the repository and keep a secure backup, with its password stored separately in a password manager. Never commit keys or paste secrets into chat. Use JDK keytool to generate a dedicated key under alias slopespeak-preview, PKCS12, RSA 3072 bits, 10,000 days. Enter a strong unique password privately when prompted.

For example, in a private terminal, outside the checkout:

    keytool -genkeypair -keystore slopespeak-preview.p12 -storetype PKCS12 -alias slopespeak-preview -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=SlopeSpeak Preview"

From a trusted authenticated GitHub CLI, set the following **repository** secrets, passing the password privately via standard input. Obtain a base64 representation of the whole PKCS12 file with no line wrapping.
- SLOPESPEAK_KEYSTORE_B64 (base64 PKCS12 file)
- SLOPESPEAK_KEYSTORE_PASSWORD (same store and key passphrase)
- Repository Actions variable SLOPESPEAK_CERT_SHA256 (public SHA-256 certificate fingerprint, with or without colons; inspect using keytool -list -v -keystore slopespeak-preview.p12 -alias slopespeak-preview).

[Repository Actions secrets and variables](https://github.com/davidhayesbc/SlopeSpeak/settings/secrets/actions). Do not configure environment secrets of another repository.

Example PowerShell (after generating the key in a private directory and authenticating gh to your personal GitHub account):

    [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path -LiteralPath .\slopespeak-preview.p12))) | gh secret set SLOPESPEAK_KEYSTORE_B64 --repo davidhayesbc/SlopeSpeak
    gh secret set SLOPESPEAK_KEYSTORE_PASSWORD --repo davidhayesbc/SlopeSpeak
    keytool -list -v -keystore .\slopespeak-preview.p12 -alias slopespeak-preview
    gh variable set SLOPESPEAK_CERT_SHA256 --body <certificate-fingerprint> --repo davidhayesbc/SlopeSpeak

Replace the fingerprint placeholder with the real public fingerprint, not a key or password. Confirm secret names and variable exist, not their values. Then the next main push automatically publishes after all checks pass. To validate setup without a new push, explicitly dispatch the Actions workflow on main with publish enabled. The release signer selects the sole private key in the PKCS12 container without assuming its provider-specific alias; the expected certificate fingerprint must match. Signing uses secrets only in the signing step; the private key stays out of the release assets; no fallback to an ephemeral/debug key.

## Version convention

version.properties defines the base semantic version. The Android workflow run number gives a monotonically increasing versionCode and preview counter (shared workflow for CI and publish). Example versionName 0.1.0-preview.7+abcdef0; release tag v0.1.0-preview.7; APK SlopeSpeak-v0.1.0-preview.7.apk. Never reset the workflow sequence or signing identity for existing installs. Future milestones must verify upgrades preserve settings and local user data.
