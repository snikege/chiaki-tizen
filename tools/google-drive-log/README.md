# Google Drive log receiver setup

This receiver stores Chiaki TV diagnostic reports as timestamped text files in your Google Drive. It uses Google Apps Script (Google-hosted; no separate server or email account configuration).

1. Open https://script.google.com/ and create a new project.
2. Replace the contents of `Code.gs` with the code in this folder.
3. Replace `REPLACE_WITH_A_LONG_RANDOM_SECRET` with a long private random value.
4. Optionally set `FOLDER_ID` to the ID of a Drive folder. Leave it blank to use My Drive.
5. Choose **Deploy → New deployment → Web app**.
6. Set **Execute as: Me** and **Who has access: Anyone**. Deploy and authorize Drive access.
7. Copy the Web app URL and append `?key=YOUR_SECRET` (use `&key=` if the URL already contains a query string).
8. In Chiaki TV, open **Settings → PSN**, paste the complete URL into **Google Drive log receiver URL**, then press **Upload log to Google Drive**.

The TV app sends the redacted diagnostic report as a `text/plain` POST. Each upload creates a file named `Chiaki-TV-YYYYMMDD-HHMMSS.txt`. The app uses `no-cors`, so the TV cannot read Google's response; it can report that the upload request was sent, but you should confirm the file appears in Drive.

Keep the URL private: it contains the upload secret. Anyone who obtains it can upload files into the configured destination. Reports redact common IP address tails and long base64-looking strings, but inspect a report before sharing it if you have unusual private information in diagnostic messages.
