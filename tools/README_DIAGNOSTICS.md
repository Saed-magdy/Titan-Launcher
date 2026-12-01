# Titan Diagnostics - Google Apps Script setup

The in-app diagnostics feature posts a sanitized technical report (JSON) to a
Google Apps Script Web App. The script validates a shared token, applies a
per-device & global daily rate limit, cleans up old rate-limit keys daily, and
emails (and/or archives) the report with screenshot attachments to the developer.

## Steps

1. Open https://script.google.com and create a new project.
2. Paste the code from `tools/titan_diagnostics.gs` into `Code.gs`.
3. Set:
   - `EMAIL_RECIPIENT` -> your developer email address
   - `TOKEN` -> a random secret string (e.g. a UUID)
4. Deploy -> New deployment -> Web app.
   - Execute as: Me (the developer)
   - Who has access: Anyone
5. Put the deployment URL (ending with `/exec`) and the same token into your
   private gitignored `build.local.ps1` (copied from `build.local.example.ps1`):
   - `$LocalDiagEndpointUrl = "https://script.google.com/macros/s/.../exec"`
   - `$LocalDiagEndpointToken = "..."`
   (Never commit live URLs/tokens into tracked source files.)
6. Rebuild the APK with `build_apk.ps1` (same platform key).
7. Test from the browser:
   `https://script.google.com/macros/s/<your-deployment-id>/exec?ping=1`
   Expected: `{"ok":true,...}`

## Optional: archive (strongly recommended for 100+ active cars)

- Free Gmail accounts allow 100 `MailApp.sendEmail` calls/day.
- Set `ARCHIVE_SPREADSHEET_ID` (Google Sheet) and `ARCHIVE_FOLDER_ID` (Google Drive)
  so reports are still saved even when the daily email quota is reached.
