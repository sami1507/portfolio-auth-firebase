# Firebase Auth + Profile (Android / Kotlin / Jetpack Compose)

A simple demo Android application built for my portfolio:

- User authentication with **Email/Password** and **Google Sign-In**  
- Full flow for **email verification** and **password reset**  
- Profile page to view and update user info (name, phone, photo) using **Firestore & Storage**

⚠️ Important: never upload secret files (like `google-services.json` or API keys) to GitHub.

---

## Quick Start
1. Set up a Firebase project and enable **Email/Password** and **Google** sign-in methods.  
2. Download the `google-services.json` file and place it inside the `app/` folder (make sure it’s listed in `.gitignore`).  
3. Copy your **Web Client ID** into `app/src/main/res/values/strings.xml` under the key `default_web_client_id`.  
4. Build and run the project in Android Studio.  

---

## Tech Stack
- Kotlin  
- Jetpack Compose (Material3)  
- Firebase Authentication / Firestore / Storage  
- Google Sign-In  
- DataStore (Preferences)  
- Coil (image loading)  

---

## Screenshots
| Sign In | Register | Verify Email | Profile |
|---------|----------|--------------|---------|
| (coming soon) | (coming soon) | (coming soon) | (coming soon) |

---

## License
MIT © 2025 Sami
