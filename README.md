# ريبو بناء تطبيق «صفحة»

ريبو واحد فيه تطبيقين بنفس اللينك والاسم والأيقونة:

- **أندرويد**: WebView بسيط يطلع **APK** (موبايل + تليفزيون/ريسيفر بالريموت).
- **ويندوز**: نافذة Electron تطلع **مثبّت EXE**.

البناء كله بيحصل على GitHub Actions. اللوحة (studio.php) بتبعت طلب، والريبو بيبني، والملفات بتطلع في Release باسم `build-<id>`.

مفيش أي مفتاح أو كلمة سر في الريبو. كلها أسرار (Secrets) في إعدادات GitHub.

---

## 1) شجرة الملفات

```
.
├── .github/workflows/build.yml      البناء كله (أندرويد + ويندوز + release)
├── scripts/
│   ├── apply_config.py              بيحوّل طلب اللوحة لإعدادات المشروعين + الأيقونة
│   └── make_result.py               بيكتب result.json (لينك + حجم + md5 + sha256)
├── android/                         مشروع أندرويد (Kotlin + Gradle)
│   ├── app-config.properties        ★ الاسم واللينك والحزمة والأرقام (بيعدله الـworkflow)
│   ├── settings.gradle.kts / build.gradle.kts / gradle.properties
│   ├── gradlew / gradlew.bat / gradle/wrapper/
│   └── app/
│       ├── build.gradle.kts         بيقرا app-config.properties + التوقيع
│       └── src/main/
│           ├── AndroidManifest.xml
│           ├── java/com/magmo3t/page/MainActivity.kt
│           ├── java/com/magmo3t/page/SwipeRefresh.kt
│           └── res/                 الأيقونة، الألوان، صفحة الأوفلاين
└── windows/                         مشروع ويندوز (Electron + electron-builder)
    ├── package.json                 ★ productName / appId (بيعدلهم الـworkflow)
    ├── app.config.json              ★ الاسم واللينك (بيعدله الـworkflow)
    ├── main.js
    ├── offline.html
    ├── icon.png
    └── build/icon.ico
```

★ = الملفات اللي الـworkflow بيعدلها قبل البناء. تقدر تعدلها بإيدك في أي وقت.

---

## 2) المطلوب منك مرة واحدة

1. **ريبو GitHub** جديد (فاضي، بدون README). الأفضل **Public** عشان لينك الـAPK يتحمّل من أي حد من غير توكن. مفيش أي سر جوه الريبو، فالـPublic مش خطر.
2. **توكن** للوحة: Fine-grained token على الريبو ده بس، صلاحية **Contents: Read and write** (دي اللي بتسمح بـrepository_dispatch وبقراءة الـrelease). التوكن ده يتخزن على السيرفر في ملف محمي، مش في صفحة HTML.
3. **أسرار التوقيع** (Secrets → Actions): تتعمل بعدين لما نعمل الـkeystore بتاعك:
   - `KEYSTORE_B64` ملف الـkeystore بترميز base64
   - `KS_PASS` كلمة سر الـkeystore
   - `KEY_ALIAS` اسم المفتاح
   - `KEY_PASS` كلمة سر المفتاح

   لو الأسرار الأربعة مش موجودة، البناء **مش بيفشل**: بيطلع `page-<id>-debug.apk` موقّع بمفتاح الـdebug، والـlog وملخص الـrun بيقولوا إنه debug. الملف ده للتجربة مش للنشر.
   الأسرار دي بتترفع من لوحة الاستوديو بضغطة (تاب GitHub) من الـkeystore المحفوظ على السيرفر.

---

## 3) أول بناء (تجربة من غير اللوحة)

1. ارفع الملفات على الريبو (الفرع الرئيسي `main`).
2. تبويب **Actions** → **build** → **Run workflow**.
3. سيب القيم الافتراضية أو غيّرها، ودوس Run.
4. بعد ٥–١٠ دقايق هتلاقي Release اسمه `build-test-1` فيه `page-test-1.apk` و`page-test-1-setup.exe` و`result.json`.

الـworkflow لازم يكون موجود على الفرع الافتراضي، وإلا الـdispatch مش هيلاقيه.

---

## 4) إزاي اللوحة تنادي البناء

```bash
curl -sS -X POST \
  -H "Authorization: Bearer <TOKEN>" \
  -H "Accept: application/vnd.github+json" \
  -H "X-GitHub-Api-Version: 2022-11-28" \
  https://api.github.com/repos/<OWNER>/<REPO>/dispatches \
  -d '{
    "event_type": "build",
    "client_payload": {
      "id": "17",
      "name": "مجموعة العمل",
      "url": "https://magmo3t-el3mal-build.ct.ws/",
      "pkg": "com.magmo3t.page",
      "type": "both",
      "version_code": "18",
      "version_name": "1.8",
      "icon_url": "https://example.com/icon.png"
    }
  }'
```

رد ناجح = **204** بدون جسم. معناها الطلب دخل الطابور، مش إن البناء خلص.

### حقول الطلب

| الحقل | إلزامي | معناه |
|---|---|---|
| `id` | أيوه | معرّف البناء، بيتحول لـtag اسمه `build-<id>` |
| `url` | أيوه | اللينك اللي التطبيق يفتحه (http/https) |
| `name` | لا | اسم التطبيق (افتراضي «صفحة») |
| `pkg` | لا | `applicationId` (افتراضي `com.magmo3t.page`) |
| `type` | لا | `android` / `windows` / `both` (افتراضي both) |
| `version_code` | لا | رقم النسخة لأندرويد. **لازم يزيد** مع كل نسخة |
| `version_name` | لا | اسم النسخة اللي يظهر للناس |
| `icon_url` | لا | لينك أيقونة PNG. **الأفضل** |
| `icon_b64` | لا | أيقونة PNG بترميز base64. سيبها للحجم الصغير (تحت ~40 كيلو) |

> حد GitHub للـpayload هو 64 كيلو بايت. أيقونة 512×512 غالبًا أكبر، فالأفضل `icon_url`.

---

## 5) إزاي اللوحة تعرف إن البناء خلص

اسأل عن الـrelease بالـtag:

```
GET https://api.github.com/repos/<OWNER>/<REPO>/releases/tags/build-<id>
```

- **404** = لسه بيبني (أو فشل قبل ما يعمل release).
- **200** = فيه release. دوّر في `assets` على اللي اسمه `result.json`، ونزّل `browser_download_url` بتاعه. جواه:

```json
{
  "ok": true,
  "id": "17",
  "tag": "build-17",
  "name": "مجموعة العمل",
  "url": "https://magmo3t-el3mal-build.ct.ws/",
  "pkg": "com.magmo3t.page",
  "type": "both",
  "versionName": "1.8",
  "versionCode": "18",
  "repo": "OWNER/REPO",
  "builtAt": "2026-12-16T05:12:00Z",
  "assets": [
    {
      "debugSigning": false,
      "kind": "apk",
      "file": "page-17.apk",
      "url": "https://github.com/OWNER/REPO/releases/download/build-17/page-17.apk",
      "size": 3456789,
      "md5": "…",
      "sha256": "…"
    },
    {
      "kind": "windows",
      "file": "page-17-setup.exe",
      "url": "https://github.com/OWNER/REPO/releases/download/build-17/page-17-setup.exe",
      "size": 78123456,
      "md5": "…",
      "sha256": "…"
    }
  ]
}
```

يعني اللوحة مش محتاجة تنزّل الملف نفسه عشان تحسب md5، ولا تفتح الـAPK. تقرا `result.json` وتكتب في الطلب: `done` + `link` + `md5` + `size` + `finished_at`.

**حد الطلبات:** من غير توكن ٦٠ طلب في الساعة لكل IP (والاستضافة مشتركة). بالتوكن ٥٠٠٠ في الساعة. خلي اللوحة تسأل كل دقيقة أو دقيقتين بالتوكن، ومتسألش كل ثانية.

---

## 6) التطبيقين بيعملوا إيه

**أندرويد**
- بيفتح `baseUrl` في WebView، وشريط الحالة بلون الصفحة.
- زرار الرجوع: بيرجع في الصفحة، ولو مفيش رجوع بيسأل «دوس رجوع تاني للخروج».
- سحب لتحت = تحديث.
- صفحة أوفلاين عربي فيها زرار «جرّب تاني» لو النت قطع أو السيرفر رجّع 5xx.
- فيديو fullscreen (زي أي مشغل).
- لينك لموقع تاني بيفتح في المتصفح، ولينك تحميل بينزل بمدير التنزيلات.
- ريموت التليفزيون: الأسهم بتتحرك، Enter بيدوس، وإطار أزرق حوالين العنصر اللي واقف عليه.
- الأذونات: الإنترنت + حالة الشبكة. مفيش كاميرا ولا موقع ولا تخزين.

**ويندوز**
- نفس اللينك في نافذة، F5 تحديث، F11 ملء الشاشة، Esc خروج من ملء الشاشة.
- صفحة أوفلاين بنفس الزرار.
- مثبّت NSIS: يختار مكان التثبيت، ويعمل اختصار على الديسكتوب وقائمة ابدأ.
- اللينك اللي بره الموقع بيفتح في المتصفح.

---

## 7) ملاحظات لازم تعرفها

- **`version_code` لازم يزيد** كل مرة تنشر فيها لنفس الحزمة، وإلا أندرويد بيرفض التحديث. اللوحة عندها حقل الرقم، خليه يزيد أوتوماتيك.
- **اسم الحزمة (`pkg`) هو هوية التطبيق**. لو غيّرته، النظام بيعتبره تطبيق جديد ويحتاج تثبيت من الأول. غيّره بس لو ده المطلوب.
- **التوقيع**: كل النسخ لازم تتوقّع بنفس المفتاح، وإلا التحديث مش هينزل فوق القديم. المفتاح بيتحفظ في الـvault ومكانه آمن.
- **الريبو Public**: لينك التحميل شغال لأي حد. لو الريبو Private، اللوحة تقدر تنزّل بالتوكن، بس العملاء لأ.
- **مفيش نشر تلقائي على الموقع**: البناء بيطلع ملف، والنشر لما تقول.
