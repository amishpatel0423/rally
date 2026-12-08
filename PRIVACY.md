# Rally privacy policy

Last updated: December 7, 2026

Rally is a workout, habit and health tracker for Android. This page explains what the app does with your data. There is no Rally server, no advertising and no analytics.

## Stored on your phone

Your workouts (sessions, exercises, sets, weights and reps), schedule, body measurements (weight, waist), physio checklists, habits, blood pressure readings and settings are kept in the app's private storage on your phone. If you add a Claude API key, it is stored on your phone only.

## Location (optional)

If you allow location access, Rally checks your location once at a time (no background tracking) to tell whether you are at your saved gym and to label where a workout happened. Your saved gym location stays on your phone. Turning coordinates into a place name uses Android's built-in geocoder, which may send the coordinates to Google.

## Sign in with Google (optional)

If you sign in, the app receives your name, email address and Google account ID from Google. It keeps them on your phone to show who is signed in and to label your backup. They are not sent anywhere else.

## Google Drive backup (only when you turn it on)

Rally can save a backup to your own Google Drive, in a **hidden app folder** that only Rally can read. It does not appear in your Drive file list, and the app cannot see any of your other Drive files (it uses the `drive.appdata` permission only).

The backup contains your Rally data listed above, including blood pressure readings, and your settings. It never contains your Claude API key.

To delete the backup: in Google Drive on the web, open **Settings → Manage apps → Rally → Options → Delete hidden app data**. Turning off Drive backup in Rally stops further backups.

## AI coach (optional, uses your own Claude API key)

If you add your own Claude API key and use the coach, Rally sends a summary of your training (recent workouts, sets and weights, body measurements) and your first name, along with your question, to Anthropic's Claude API using your key. Blood pressure readings are not included. Anthropic's privacy policy applies: https://www.anthropic.com/legal/privacy

## Exercise pictures and music

Exercise pictures are downloaded from a public exercise library on GitHub (raw.githubusercontent.com). No personal data is sent with these requests. The music button opens YouTube Music in your browser or the YouTube Music app.

## Export and sharing

You can export your data to a file or share it with other apps. This only happens when you choose to, and the file goes only where you send it.

## Sharing

Rally does not sell or share your data. The only data that leaves your phone is described above: to Google (sign-in, Drive backup, geocoding), to Anthropic (the coach, with your own key) and wherever you choose to export.

## Contact

Questions: open an issue at https://github.com/amishpatel0423/rally/issues
