/**
 * Chiaki for Tizen - Google Drive log receiver.
 * Deploy as a Web App, execute as your account, allow access to anyone.
 * Set LOG_SECRET to a long random value and append ?key=VALUE to the URL
 * saved in the TV app. Logs are written as timestamped .txt files in Drive.
 */
const LOG_SECRET = 'REPLACE_WITH_A_LONG_RANDOM_SECRET';
const FOLDER_ID = ''; // Optional: existing Drive folder ID; blank = My Drive root.

function doPost(e) {
  try {
    const key = e && e.parameter && e.parameter.key || '';
    if (!LOG_SECRET || LOG_SECRET.indexOf('REPLACE_') === 0 || key !== LOG_SECRET) {
      return ContentService.createTextOutput('unauthorized');
    }
    const body = e && e.postData && e.postData.contents || '';
    if (!body || body.length > 200000) {
      return ContentService.createTextOutput('invalid payload');
    }
    const stamp = Utilities.formatDate(new Date(), Session.getScriptTimeZone(), 'yyyyMMdd-HHmmss');
    const folder = FOLDER_ID ? DriveApp.getFolderById(FOLDER_ID) : DriveApp.getRootFolder();
    folder.createFile('Chiaki-TV-' + stamp + '.txt', body, MimeType.PLAIN_TEXT);
    return ContentService.createTextOutput('ok');
  } catch (err) {
    return ContentService.createTextOutput('error: ' + String(err));
  }
}
