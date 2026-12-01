/**
 * Titan Launcher - Diagnostics Webhook (Google Apps Script)
 * Developer inbox: sends sanitized technical problem reports to the developer's email.
 *
 * SETUP (5 minutes):
 * 1. Open https://script.google.com -> New project (or update your existing deployment).
 * 2. Paste this code into Code.gs.
 * 3. Set EMAIL_RECIPIENT and TOKEN below (never commit your live token to public git).
 * 4. Deploy -> New deployment -> Web app:
 *      Execute as: Me (the developer)
 *      Who has access: Anyone
 * 5. Put the deployment URL and TOKEN in your private build.local.ps1:
 *      $LocalDiagEndpointUrl   = "https://script.google.com/macros/s/.../exec"
 *      $LocalDiagEndpointToken = "..."
 *    Then rebuild the APK with build_apk.ps1.
 * 6. Test: https://<deployment-url>?ping=1 -> should return {"ok":true,...}.
 */

var EMAIL_RECIPIENT = "YOUR_EMAIL_HERE";
var TOKEN = "CHANGE_ME_TO_A_RANDOM_UUID";
var EMAIL_SUBJECT_PREFIX = "[Titan Diagnostics]";

var ARCHIVE_SPREADSHEET_ID = ""; // optional: Google Sheet archive (recommended for high volume)
var ARCHIVE_FOLDER_ID = "";      // optional: Google Drive folder for JSON + screenshots

var MAX_REPORT_BYTES = 2500000;
var RATE_LIMIT_PER_DEVICE_PER_DAY = 10;
var RATE_LIMIT_AUTO_PER_DAY = 3;
// Reserve part of Gmail's 100/day MailApp quota so manual user reports still get through
// even if a widespread bug triggers automatic freeze/crash reports across many cars.
var GLOBAL_MAX_EMAILS_PER_DAY = 85;
var GLOBAL_MAX_AUTO_EMAILS_PER_DAY = 55;
var MIN_REMAINING_QUOTA_FOR_AUTO = 20;

function doGet(e) {
  if (e && e.parameter && e.parameter.ping === "1") {
    return respond({ ok: true, time: new Date().toISOString() });
  }
  return respond({ ok: true, service: "titan-diagnostics" });
}

function doPost(e) {
  var lock = LockService.getScriptLock();
  if (!lock.tryLock(15000)) {
    return respond({ ok: false, error: "lock_timeout" });
  }
  var out = { ok: false };
  try {
    if (!e || !e.postData || !e.postData.contents) {
      out.error = "bad_request";
      return respond(out);
    }
    var raw = e.postData.contents;
    var payload = JSON.parse(raw);
    if (!TOKEN || TOKEN === "CHANGE_ME_TO_A_RANDOM_UUID" || payload.token !== TOKEN) {
      out.error = "unauthorized";
      return respond(out);
    }
    if (typeof payload.reportId !== "string" || !payload.reportId) {
      payload.reportId = Utilities.getUuid();
    }

    var report = payload;
    var size = String(raw).length;
    if (size > MAX_REPORT_BYTES) report = trimReport(report);

    var day = Utilities.formatDate(new Date(), Session.getScriptTimeZone(), "yyyy-MM-dd");
    var props = PropertiesService.getScriptProperties();
    cleanupOldRateKeys(props, day);

    // Normalize deviceId so arbitrary long strings cannot pollute ScriptProperties.
    var rawDev = typeof report.deviceId === "string" ? report.deviceId : "";
    var devKey = /^[A-Za-z0-9\-]{8,64}$/.test(rawDev) ? rawDev : "unknown";
    var isAuto = (report.type === "freeze" || report.type === "crash");

    var dayKey = "diag_" + day + "_" + devKey;
    var sentToday = parseInt(props.getProperty(dayKey) || "0", 10);
    var deviceLimit = isAuto ? RATE_LIMIT_AUTO_PER_DAY : RATE_LIMIT_PER_DEVICE_PER_DAY;
    if (sentToday >= deviceLimit) {
      out.error = "rate_limited";
      return respond(out);
    }

    // Global daily email caps + MailApp quota check.
    var globalKey = "diag_global_" + day;
    var globalAutoKey = "diag_global_auto_" + day;
    var globalSent = parseInt(props.getProperty(globalKey) || "0", 10);
    var globalAutoSent = parseInt(props.getProperty(globalAutoKey) || "0", 10);
    var remainingQuota = 0;
    try {
      remainingQuota = MailApp.getRemainingDailyQuota();
    } catch (qErr) {
      remainingQuota = 100;
    }

    var canEmail = (remainingQuota > 0) && (globalSent < GLOBAL_MAX_EMAILS_PER_DAY);
    if (isAuto && (globalAutoSent >= GLOBAL_MAX_AUTO_EMAILS_PER_DAY || remainingQuota <= MIN_REMAINING_QUOTA_FOR_AUTO)) {
      canEmail = false;
    }

    // Strip the shared secret before attaching or archiving the report JSON.
    var cleanReport = {};
    for (var k in report) {
      if (Object.prototype.hasOwnProperty.call(report, k) && k !== "token") {
        cleanReport[k] = report[k];
      }
    }

    var body = renderEmailBody(cleanReport);
    var attachments = [];
    try {
      var reportBlob = Utilities.newBlob(
        JSON.stringify(cleanReport, null, 2),
        "application/json",
        "report_" + (cleanReport.reportId || "report") + ".json"
      );
      attachments.push(reportBlob);
    } catch (err) {
      Logger.log("json attach failed: " + err);
    }

    var screenshots = cleanReport.screenshots || [];
    for (var i = 0; i < screenshots.length; i++) {
      var s = screenshots[i];
      var data = (s && s.data) ? s.data : "";
      var idx = data.indexOf("base64,");
      if (idx >= 0) data = data.substring(idx + 7);
      if (!data) continue;
      try {
        var bytes = Utilities.base64Decode(data);
        var blob = Utilities.newBlob(bytes, s.mime || "image/jpeg", s.name || ("screenshot_" + (i + 1) + ".jpg"));
        attachments.push(blob);
      } catch (err) {
        Logger.log("screenshot decode failed: " + err);
      }
    }

    var archived = false;
    if (ARCHIVE_SPREADSHEET_ID) {
      try {
        var ss = SpreadsheetApp.openById(ARCHIVE_SPREADSHEET_ID);
        var sheet = ss.getSheets()[0];
        sheet.appendRow([
          new Date(),
          cleanReport.reportId,
          cleanReport.type,
          cleanReport.app && cleanReport.app.versionName,
          cleanReport.device && cleanReport.device.model,
          cleanReport.device && cleanReport.device.android,
          cleanReport.device && cleanReport.device.sdk,
          cleanReport.device && cleanReport.device.abis ? JSON.stringify(cleanReport.device.abis) : "",
          (cleanReport.resources && cleanReport.resources.batteryPct) || "",
          (cleanReport.state && cleanReport.state.source) || "",
          (cleanReport.events ? cleanReport.events.length : 0),
          screenshots.length,
          cleanReport.note || ""
        ]);
        archived = true;
      } catch (err) {
        Logger.log("archive write failed: " + err);
      }
    }
    if (ARCHIVE_FOLDER_ID && attachments.length) {
      try {
        var folder = DriveApp.getFolderById(ARCHIVE_FOLDER_ID);
        for (var j = 0; j < attachments.length; j++) {
          folder.createFile(attachments[j]);
        }
        archived = true;
      } catch (err) {
        Logger.log("drive write failed: " + err);
      }
    }

    if (canEmail && EMAIL_RECIPIENT && EMAIL_RECIPIENT !== "YOUR_EMAIL_HERE") {
      MailApp.sendEmail({
        to: EMAIL_RECIPIENT,
        subject: EMAIL_SUBJECT_PREFIX + " " + cleanReport.type + " - "
          + (cleanReport.device && cleanReport.device.model ? cleanReport.device.model : "device"),
        body: body,
        htmlBody: escapeHtml(body).replace(/\n/g, "<br>"),
        attachments: attachments.length ? attachments : []
      });
      props.setProperty(globalKey, String(globalSent + 1));
      if (isAuto) props.setProperty(globalAutoKey, String(globalAutoSent + 1));
    } else if (!archived) {
      // Neither email quota nor archive was available: ask client to retry later.
      out.error = "quota_exceeded";
      return respond(out);
    }

    props.setProperty(dayKey, String(sentToday + 1));
    out.ok = true;
    out.error = null;
    return respond(out);
  } catch (err) {
    Logger.log("diag doPost error: " + err);
    out.error = "bad_request";
    return respond(out);
  } finally {
    lock.releaseLock();
  }
}

/** Purges rate-limit keys from previous days so ScriptProperties never hits its 500 KB limit. */
function cleanupOldRateKeys(props, today) {
  try {
    var lastClean = props.getProperty("diag_last_cleanup_day") || "";
    if (lastClean === today) return;
    var all = props.getProperties();
    var todayPrefix = "diag_" + today + "_";
    var todayGlobal = "diag_global_" + today;
    var todayGlobalAuto = "diag_global_auto_" + today;
    for (var key in all) {
      if (!Object.prototype.hasOwnProperty.call(all, key)) continue;
      if (key.indexOf("diag_") !== 0) continue;
      if (key === "diag_last_cleanup_day" || key === todayGlobal || key === todayGlobalAuto) continue;
      if (key.indexOf(todayPrefix) === 0) continue;
      props.deleteProperty(key);
    }
    props.setProperty("diag_last_cleanup_day", today);
  } catch (err) {
    Logger.log("cleanupOldRateKeys failed: " + err);
  }
}

function respond(out) {
  return ContentService.createTextOutput(JSON.stringify(out)).setMimeType(ContentService.MimeType.JSON);
}

function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
}

function trimReport(report) {
  var copy = report;
  if (copy.screenshots && copy.screenshots.length) {
    copy.screenshots = copy.screenshots.slice(0, 2);
  }
  var text = JSON.stringify(copy);
  if (text.length > MAX_REPORT_BYTES) {
    copy.logcat = undefined;
    copy.systemLogs = undefined;
  }
  return copy;
}

function renderEmailBody(report) {
  var lines = [];
  lines.push("Titan Launcher diagnostic report");
  lines.push("=========================");
  lines.push("Report ID: " + (report.reportId || "-"));
  lines.push("Type: " + (report.type || "-"));
  lines.push("Time: " + (report.createdAt || "-"));
  lines.push("App: " + (report.app && report.app.versionName ? report.app.versionName : "-")
    + " (code=" + (report.app && report.app.versionCode) + ")");
  lines.push("Device: " + (report.device && report.device.manufacturer ? report.device.manufacturer + " " : "")
    + (report.device && report.device.model ? report.device.model : "-"));
  lines.push("OS: " + (report.device && report.device.android ? report.device.android : "-")
    + " (sdk=" + (report.device && report.device.sdk) + ")");
  lines.push("Source: " + (report.state && report.state.source ? report.state.source : "-"));
  lines.push("Events captured: " + (report.events ? report.events.length : 0));
  if (report.note) {
    lines.push("");
    lines.push("User note: " + report.note);
  }
  var ev = report.event || report.freeze;
  if (ev) {
    if (ev.thresholdMs !== undefined || ev.stillFrozenAfterMs !== undefined) {
      lines.push("Freeze info: threshold=" + ev.thresholdMs
        + "ms detectedAt=" + ev.detectedAtElapsedMs
        + "ms stillFrozenAfter=" + ev.stillFrozenAfterMs
        + "ms secondShot=" + Boolean(ev.secondScreenshot));
    }
    if (ev.crashThread || ev.crashMessage) {
      lines.push("Crash info: thread=" + (ev.crashThread || "-") + " message=" + (ev.crashMessage || "-"));
    }
  }
  lines.push("Thread dump: " + (report.threadDump ? report.threadDump.length : 0) + " chars");
  lines.push("Logcat: " + (report.logcat ? report.logcat.length : 0) + " chars");
  lines.push("System logs: " + (report.systemLogs ? report.systemLogs.length : 0) + " chars");
  lines.push("Screenshots: " + (report.screenshots ? report.screenshots.length : 0));
  lines.push("");
  lines.push("Full report attached as JSON.");
  return lines.join("\n");
}
