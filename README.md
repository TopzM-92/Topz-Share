# Topz Share

Offline file sharing para sa Android. Walang ads, walang subscription, walang tracking.

## Workflows

| File | Kailan tumatakbo | Ano ang ginagawa |
|---|---|---|
| `ci.yml` | Bawat push sa `main` at bawat PR | Lint, unit tests, debug APK |
| `build.yml` | Manual, o kapag nag-push ng tag na `v*` | Signed release APK at AAB, may opsyonal na draft GitHub Release |
| `unpack.yml` | Kapag may bagong `incoming/*.zip` | Ia-unzip sa repo, magko-commit, tapos tatawag ng CI |

## Unang setup

1. Gumawa ng **public** repo sa GitHub, at i-upload ang laman ng folder na ito.
2. Settings, Actions, General, Workflow permissions: piliin ang **Read and write permissions**.
3. Para sa signed release, gumawa ng keystore at i-encode:
   ```
   keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias topz
   base64 -w0 release.jks
   ```
4. Idagdag sa Settings, Secrets and variables, Actions: `KEYSTORE_B64`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
   Kung wala ang mga ito, unsigned ang release build.

## Paano mag-update gamit ang zip

1. I-zip ang source (may `app/`, `build.gradle.kts`, atbp.).
2. I-upload sa `incoming/update.zip` sa `main` branch.
3. Awtomatiko itong ia-unpack, ico-commit, at ibi-build ng CI.

Ang `.github/workflows` at `.git` sa loob ng zip ay hindi isusulat, para hindi masira ang mga workflow.

## Seguridad ng public repo

- Huwag mag-commit ng keystore o password. Sa GitHub Secrets lang ang mga ito.
- Makikita ng publiko ang anumang zip na ia-upload sa `incoming/`, pati sa commit history. Huwag maglagay ng personal na file doon.
- Sa Settings, Actions, General, piliin ang "Require approval for all outside collaborators".
- Maglagay ng branch protection rule sa `main`.

## License

GPL-3.0. Tingnan ang [LICENSE](LICENSE). Libre at open source ang app na ito, at dapat manatiling ganoon ang anumang fork nito.

## Roadmap

- MVP: hotspot o same Wi-Fi, QR pairing, HTTPS na may fingerprint, send at receive, history
- Susunod: Web Share (opsyonal, naka-off bilang default), APK sharing, resume
- Mamaya: Wi-Fi Direct, phone clone
