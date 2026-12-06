# Rural Clinic Appointment Booking

A native Java Android project for booking appointments at participating rural clinics. Patients register with an email address, view upcoming clinic slots in IST, reserve a time, and see or cancel their bookings. It uses Firebase Authentication and Cloud Firestore.

## Run in Android Studio

1. Install Android Studio with the Android 35 SDK and use JDK 17 for Gradle. The project uses Android Gradle Plugin 8.9.2 and Gradle 8.11.1. The included Gradle wrapper downloads the required Gradle version during the first sync.
2. In [Firebase Console](https://console.firebase.google.com/), create a project and register an Android app with the package name `com.ruralclinic.booking`. Download its `google-services.json` and place it in the `app/` folder.
3. Under Authentication → Sign-in method, enable **Email/Password**. Create the **default Cloud Firestore database** in production mode.
4. From this folder, use the [Firebase CLI](https://firebase.google.com/docs/cli) to deploy the rules and index. Run `firebase login` and then `firebase deploy --only firestore --project YOUR_FIREBASE_PROJECT_ID`. Wait until the `slots` index is enabled before opening the slot list.
5. Create a future demo slot using the field table below. Open the folder in Android Studio, sync Gradle, and run the app on an Android 8.0+ emulator or phone with internet access. Create a test account and book the demo slot.

To build a debug APK after setup, run `.\gradlew.bat assembleDebug` in Windows PowerShell or `./gradlew assembleDebug` on macOS/Linux. The APK appears at `app/build/outputs/apk/debug/app-debug.apk`.

## Add clinic slots

In the Firestore Console, add a document to the top-level `slots` collection. Use a unique document ID for each appointment time at each clinic.

| Field | Firestore type | Example |
| --- | --- | --- |
| `clinic` | String | River Road Clinic (Demo) |
| `service` | String | General consultation |
| `startsAt` | Timestamp | A future date and time |
| `booked` | Boolean | false |

To populate a demo week with 42 slots for two fictional clinics, install Node.js 22 and run the following from the project folder. Use Application Default Credentials with Firestore write access in the chosen project. For local development with Google Cloud CLI installed, run `gcloud auth application-default login`.

```sh
npm install --no-save firebase-admin
node tools/seed-slots.cjs YOUR_FIREBASE_PROJECT_ID
```

The script uses stable IDs and creates only missing slots. It preserves existing bookings. Manage clinic schedules in the Firestore Console through an authorized staff account. Create a fresh slot document when adding a new time.

## How bookings work

| Firestore path | Purpose |
| --- | --- |
| `slots/{slotId}` | Clinic, service, start time, and availability. Readable by signed-in users. |
| `patients/{uid}/appointments/{slotId}` | A patient's booking details. Readable only by that patient through the app. |

The Android client uses a Firestore transaction to reserve a slot and create the patient's appointment together. Cancellation deletes that appointment and reopens its future slot in the same transaction. Security rules check both writes, restrict client edits to availability, and use server time to block bookings or cancellations for past slots. Completed appointments stay visible in My visits. The app shows up to 100 open upcoming times, displays times in IST, and needs an internet connection for current availability and booking changes.

## Demo checklist

1. Register two test accounts and open the same available slot on two devices.
2. Try booking from both devices. Exactly one account should get a confirmed appointment.
3. Open **My visits** on both accounts. Only the account with the booking should see it.
4. Cancel the appointment from that account, then tap **Refresh** on the second device. The slot should be available again.
5. Try loading the app with the device offline. The current schedule should show a connection or reload message.
6. In Firestore's Rules Playground, confirm that a signed-out read and a read of another patient's appointment both fail.

## Source layout

| Path | Purpose |
| --- | --- |
| `app/src/main/java/com/ruralclinic/booking/MainActivity.java` | Android screens and user interactions |
| `app/src/main/java/com/ruralclinic/booking/BookingRepository.java` | Firebase queries and booking transactions |
| `firestore.rules`, `firestore.indexes.json` | Database permissions and availability index |
| `tools/seed-slots.cjs` | Optional demo data generator |

The project is intended for a college demonstration with fictional clinics and test accounts. Scheduling is managed in Firebase Console, and the app stores appointment details without collecting symptoms or clinical notes.

## References

- [Add Firebase to your Android project](https://firebase.google.com/docs/android/setup)
- [Firestore transactions](https://firebase.google.com/docs/firestore/manage-data/transactions)
- [Firestore security rule conditions](https://firebase.google.com/docs/firestore/security/rules-conditions)
- [Android Gradle Plugin 8.9 compatibility](https://developer.android.com/build/releases/agp-8-9-0-release-notes)
