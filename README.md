# Firebase Auth + Profile

Android portfolio demo using Kotlin, Jetpack Compose, Material 3, Credential Manager and Firebase. Create an email account, verify the address, reset the password, or use Google in a configured release. Only the verified owner may read or change a profile and its photo.

## Local checks

Use JDK 21, Android SDK 36, the checked-in Gradle wrapper, Node 20+ and a dedicated Android emulator. No JSON file or cloud account is needed. Debug installs as `com.sami.authapp.local` and connects only to the host emulators on 10.0.2.2. Use one Android emulator and no physical devices for the connected tests. Test accounts and messages stay in the Emulator Suite.

```sh
npx firebase-tools@14.27.0 emulators:start --project demo-authprofile --only auth,firestore,storage
```

In another terminal use the following commands. On Windows use `gradlew.bat`.

```sh
node tests/emulators.mjs
./gradlew testDebugUnitTest lintDebug connectedDebugAndroidTest
./gradlew installDebug
```

Use a fictitious address. Open the local verification link printed by the Auth emulator, then select **Check verification**. Save a name and optional phone number and choose a photo. Force-stop and reopen the app, confirm the saved data and sign out. Use **Forgot password?** and the link in the emulator terminal to choose a new password. Verify the previous credentials fail. Never share emulator logs or codes.

Firestore stores only name and phone in `profiles/{uid}`. Saves check the previous document in a transaction. When another session has changed it, copy your edits before reloading. Photos are re-encoded as JPEG at most 1 MiB in `avatars/{uid}/portrait.jpg`. Photo and text saves are independent. Photos are read with the authenticated SDK. The rules check type and size, not file contents. Google sign-in is unavailable in the local build.

## Release preparation

Use a separate test project first. Register `com.sami.authapp` with the certificate fingerprints for the intended signing key, enable Email/Password and Google, configure Firestore and Storage, and review the supplied rules. Use a dedicated project or merge the rules with the existing policies after review. Do not overwrite other collections' policies. This is the first schema. No migration from the original greeting screen is required.

Place the ignored `google-services.json` in `app/src/release/`. It must include a Web OAuth client so the plugin generates `default_web_client_id`. Keep it and all signing material outside version control. Run `./gradlew clean testDebugUnitTest lintDebug assembleRelease bundleRelease`. Without configuration the unsigned build is for compilation checks and shows a setup message. Never distribute it. Verify the configured and signed build with two test accounts, real Google consent, email links, rotation, a photo from the device picker, offline retry and restart before distribution.

After any approved rollout check the same journeys and the denied cross-account requests. To roll back, stop distribution and restore the previous approved binary and rules together. Preserve documents and objects. Do not clear application data as a migration. The original build has no account screens.

## Verification record

API 37 emulator and local Firebase services covered email verification, password reset, profile save across force-stop, concurrent edits, photo round-trip and authorization failures. The Google provider, live email, signed release and store process remain unverified.

MIT © 2025 Sami
