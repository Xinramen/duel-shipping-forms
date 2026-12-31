# Duel Shipping Forms

An Android 8.0+ editor for the Duel to Taiwan commercial invoice and packing list. Download the APK from Releases and open it on your phone. The editor opens with the built-in Taiwan layout. Existing installations with a saved private template keep using it.

Edit the six-line notify-party block and the positive whole quantity. Each unit contributes $52 to the amount, 28 kg to net weight and 30 kg to gross weight. Export Excel file opens the Android save picker. Workbook contents stay on the device.

## Releases

Increase `version.txt` on `main` (for example, 1.0.0 to 1.0.1), commit the changes, then run `./publish.ps1` on the signing computer with Git and GitHub CLI installed and authenticated. The script signs the APK locally, pushes the source, and publishes the APK as a stable GitHub Release tagged with the version. The app checks the latest stable release on launch and from **Check for updates**. Tap Update. The app downloads the release into an Android installer session, verifies its GitHub SHA-256 digest, and requests installation. Android may ask you to allow installations from this app or confirm the update. Versions through 1.0.3 use the earlier browser download flow for their last update.

## Local build

Install JDK 17, Python 3.9+ and Android SDK platform 36 with build-tools 36.0.0. Set `JAVA_HOME`, `ANDROID_HOME`, `SIGNING_KEYSTORE` and `SIGNING_PASSWORD`. Use the original PKCS12 keystore with alias `shipping` for every update. Run `python build.py` and find the signed APK under `build/`. On the original Windows setup the release script can also load the keystore and Windows-protected password from the sibling `signing` directory. Keep a secure backup of the signing key and password for future releases.

## Templates

To make a local edition that opens directly with a supplied workbook, run `python build.py --template "path/to/template.xlsx"`. Install `build/DuelShippingForms-Taiwan.apk`. On launch it saves the included template to the app's private storage so subsequent public updates can keep using it. The public release script publishes the APK with the clean default layout.

`TaiwanForm.java` contains the Taiwan workbook identification, cell mapping and export rules. The activity handles Android file selection and update prompts. Register a separate form and editor when adding a different layout. The public default contains the invoice layout with the shipper and account-party details prefilled.
