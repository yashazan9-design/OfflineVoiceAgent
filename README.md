# OfflineVoiceAgent — Android Voice-to-Action Assistant (Kotlin)

Ye ek complete, ready-to-build **Android (Kotlin + Jetpack Compose)** project hai jo aapki aawaz sunke phone par turant kaam kar sakta hai — **bina internet (offline)** bhi.

## Is Project Mein Kya-Kya Built-In Hai?
1. **Calls & Contacts Lookup:** `"Papa ko call lagao"` / `"Call Rahul"` — phone contacts se number dhoondhkar seedha call lagata hai.
2. **WhatsApp Message Automation:** `"WhatsApp pe Rahul ko bhejo main 5 minute mein aa raha hoon"` — WhatsApp kholkar message fill karta hai aur Accessibility Service ke zariye Send tap karta hai. *(Note: Message deliver hone ke liye internet chahiye hoga, par command parsing aur typing offline kaam karti hai.)*
3. **Alarms & Reminders:** `"Subah 6 baje alarm laga do"` / `"Set alarm 7:30 am"` / `"Reminder laga do dawai lena hai"`.
4. **Phone Settings & Hardware:** `"Torch on karo"` / `"Flashlight band karo"`, `"Volume badhao"` / `"Volume kam karo"`, `"Wi-Fi settings kholo"`, `"Bluetooth settings kholo"`.
5. **App Launching:** `"YouTube kholo"` / `"Open Camera"` — phone mein installed kisi bhi app ko naam se kholta hai.
6. **Screen Control (Accessibility Service):** `"Send par tap karo"`, `"Neeche scroll karo"`, `"Upar scroll karo"`, `"Back jao"`, `"Home screen par jao"`, `"Notification kholo"`.
7. **Offline Voice Engine:** Android 13+ ka built-in `createOnDeviceSpeechRecognizer()` default use hota hai (bina internet). Saath hi **Sherpa-ONNX** (offline Hindi/Hinglish Whisper) aur **LiteRT-LM + FunctionGemma** ke liye clean hooks ready hain.

---

## Phone Par Install (APK Build) Kaise Karein?

### Step 1: Project Open Karein
1. Apne laptop/PC par **Android Studio** (Ladybug / Meerkat ya newer) install karein.
2. Is ZIP ko extract karein aur Android Studio mein **Open** par click karke `OfflineVoiceAgent` folder select karein.
3. Gradle sync poora hone dein (pehle build ke liye PC par internet chahiye hoga taaki Android libraries download ho sakein).

### Step 2: Phone Connect Karein aur Run Karein
1. Apne Android phone mein **Settings > About Phone** mein jaakar **Build Number** par 7 baar tap karein (Developer Options on ho jayega).
2. **Developer Options > USB Debugging** ko ON karein.
3. Phone ko USB cable se PC se connect karein aur Android Studio mein green **Run (▶)** button dabayein.
   *(Ya **Build > Build Bundle(s) / APK(s) > Build APK(s)** se `.apk` file banakar phone mein transfer karke install karein.)*

### Step 3: App Setup (Pehli Baar)
1. App kholkar **Microphone**, **Contacts**, aur **Phone Call** permissions allow karein.
2. App ke andar **"Enable Accessibility Service"** button par tap karein aur **OfflineVoiceAgent** ko ON karein (ye screen tap aur WhatsApp automation ke liye zaroori hai).
3. Phone ki **Battery Settings** mein is app ko **Unrestricted** set karein taaki background mein band na ho.
4. **Offline Speech Pack (Recommended):** Phone ki **Settings > System > Languages & input > On-device speech recognition** mein jaakar **Hindi (India)** aur **English (India)** offline packs download kar lein.

---

## Optional Upgrade: Sherpa-ONNX + FunctionGemma (Full Edge AI)
- **Better Offline Hinglish STT:** `k2-fsa/sherpa-onnx` Android AAR add karke `VoiceListeningService.kt` ke `OfflineSttEngine` hook mein quantized Whisper/IndicConformer model load karein.
- **Natural AI Function Calling:** `OfflineLlmRouter.kt` mein Google **LiteRT-LM** (`com.google.ai.edge.litertlm`) aur `FunctionGemma-270M (.litertlm)` connect karein taaki complex Hinglish sentences bhi offline tool-calling se handle ho sakein.
