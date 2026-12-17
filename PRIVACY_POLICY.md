# Privacy Policy for Annapurna

**Effective Date:** December 14, 2026  
**Developer:** Shashank Singh  
**Package ID:** `io.github.shashanks1011.annapurna`  
**License:** MIT  

Annapurna is an offline-first, open-source family cookbook, meal planner, and kitchen assistant. Your privacy is respected by design: **Annapurna does not collect, track, sell, or share any personal data.**

---

## 1. Local-Only Data Storage
All recipes, ingredients, cooking instructions, meal plans, grocery lists, pantry items, preferences, and locally saved photos or videos are stored **exclusively on your device** in local app storage and the local Room database (`android:allowBackup="false"`).

Annapurna does **not**:
- Require any account or sign-in
- Run any analytics, telemetry, crash-reporting, or advertising SDKs
- Upload your recipes, meal plans, or media to any developer server

---

## 2. Permissions & Network Access
- **`INTERNET` & `ACCESS_NETWORK_STATE`:** Used only when you explicitly choose to import a recipe from a web URL or stream a linked YouTube / Instagram / web cooking video. When you connect to an external website or video platform, that third-party service handles the request according to its own privacy policy. If the optional "Translate imported recipes to English" setting is on, a translation language pack may be downloaded over Wi-Fi; the translation itself happens on your device and the imported text is not sent anywhere for translation.
- **`POST_NOTIFICATIONS` (Optional):** Used solely on your device to display an alert when a background cooking timer finishes.

---

## 3. Backups & Sharing
You stay in complete control of your data. Exporting recipes as JSON or portable `.zip` bundles happens locally on your device only when you trigger an export or share action.

---

## 4. Source Code & Contact
Annapurna's full source code is publicly auditable at https://github.com/ShashankS1011/Annapurna.  
For privacy questions, open an issue on GitHub or review [SECURITY.md](SECURITY.md).
