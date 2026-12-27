# ساخت و نصب لانچر فارسی روی TSCO TAB ECO

پوشهٔ پروژه روی این لپ‌تاپ `C:\Users\asus\Desktop\Tesco\CleanYourTV` است. در GitHub Desktop از **File → Add local repository** همین پوشه را اضافه کن. روی شاخهٔ `main` دکمهٔ **Push origin** را بزن تا کامیت محلی به فورک `mimibede/cleanyourtv` برود. ساخت APK روی runner گیت‌هاب انجام می‌شود.

## کلید امضا، فقط بار اول

اگر برای همین شناسهٔ برنامه از قبل کلید انتشار داری، همان را استفاده کن. برای ساخت کلید جدید می‌توانی با `keytool` موجود در Java 17، در پوشه‌ای **بیرون از مخزن** این دستورها را اجرا کنی. هنگام درخواست، یک رمز قوی وارد کن. برای PKCS12 همان رمز را برای فایل و کلید انتخاب کن.

```powershell
keytool -genkeypair -keystore tsco-home.p12 -storetype PKCS12 -alias tsco-home -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=TSCO Home"
keytool -list -v -keystore tsco-home.p12 -alias tsco-home
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\tsco-home.p12))) | Set-Clipboard
```

در فورک به **Settings → Secrets and variables → Actions** برو و موارد زیر را ثبت کن.

| نوع | نام | مقدار |
| --- | --- | --- |
| Secret | `TSCO_KEYSTORE_BASE64` | محتوای Base64 کپی‌شده |
| Secret | `TSCO_STORE_PASSWORD` | رمز فایل |
| Secret | `TSCO_KEY_PASSWORD` | رمز کلید |
| Variable | `TSCO_CERT_SHA256` | اثرانگشت SHA-256 نمایش‌داده‌شده توسط `keytool -list -v` |
| Variable اختیاری | `TSCO_KEY_ALIAS` | نام کلید، اگر با `tsco-home` فرق دارد |

فایل کلید و رمزها را در محل امن پشتیبان بگیر و در Git قرار نده. برای همهٔ نسخه‌های بعدی این کلید و شناسهٔ برنامه را حفظ کن. برای نسخهٔ تازه، **Run workflow** را دوباره بزن تا شمارهٔ نسخه افزایش یابد.

## دریافت APK و تست روی باکس

1. در **Actions** فورک، در صورت نیاز Actions را فعال کن. گردش کار **Build TSCO launcher APK** را از شاخهٔ `main` با **Run workflow** اجرا کن.
2. پس از موفقیت اجرا، از **Artifacts** فایل `TSCO-Home-universal` را بگیر و ZIP را باز کن. فایل `TSCO-Home-universal.apk` را با USB یا Send Files to TV منتقل کن. در صورت درخواست اندروید، فقط به اپی که APK را باز می‌کند اجازهٔ نصب بده.
3. پس از نصب، **خانهٔ فارسی تسکو** را از فهرست برنامه‌های Next UI باز کن. با کنترل مسیر بالا تا تقویم و Bluetooth و مسیر پایین تا بقیهٔ اپ‌ها و کتابخانه را امتحان کن. در کتابخانه، «بازگشت به لانچر اصلی (Next UI)» باید صفحهٔ انتخاب Home پیش‌فرض را باز کند. اگر فریمور صفحهٔ اختصاصی را نداشت، میانبر تنظیمات عمومی را باز می‌کند. مسیر انتخاب Home را پیش از تغییر پیش‌فرض در دستگاه خودت پیدا و آزمایش کن.
4. برای جایگزینی تصویر، JPG، PNG یا WebP را در `/sdcard/Pictures/LauncherWallpapers` بگذار و مجوز حافظه را بده. بیدارشدن پیاپی را با چند تصویر امتحان کن. با پوشهٔ خالی، تصویر داخلی نمایش داده می‌شود.
5. برای سابقهٔ کل دستگاه، روی دکمهٔ Settings لانچر OK را نگه دار و «دسترسی به سابقهٔ استفاده» را انتخاب کن. در صفحهٔ سیستم مجوز خانهٔ فارسی تسکو را فعال کن. اگر صفحه در فریمور موجود نبود یا مجوز را نخواستی، لانچر اجراهای خودش را ثبت می‌کند.
6. یک‌بار هوا را با اینترنت بگیر و بعد در حالت آفلاین، مقدار ذخیره‌شده را بررسی کن. تقویم را با OK باز کن، ماه را عوض کن و یک روز را برای افزودن مناسبت شخصی انتخاب کن. دادهٔ قمری داخلی بر پایهٔ جدول‌های ۲۰۲۶ و ۲۰۲۷ است و تاریخ‌های احتمالی برچسب دارند. [۲۰۲۶](https://www.timeanddate.com/holidays/iran/2026) · [۲۰۲۷](https://www.timeanddate.com/holidays/iran/2027) · [Open-Meteo](https://open-meteo.com/en/docs)
7. از تنظیمات اسکرین‌سیور باکس **ساعت فارسی تسکو** را انتخاب و پیش‌نمایش کن. ساعت، تاریخ و هاله را در دو نوبت حرکت بررسی کن. اگر فریمور صفحهٔ انتخاب را ندارد ولی ADB در اختیار داری، دو دستور زیر فقط تنظیم مؤلفهٔ اسکرین‌سیور را تغییر می‌دهند.

```sh
adb shell settings get secure screensaver_components
adb shell settings put secure screensaver_components ir.tsco.persianhome/com.gathin.tvhome.ClockDream
```

خروجی دستور اول را برای بازگرداندن تنظیم قبلی نگه دار. اگر مقدار اولیه `null` بود، برای بازگرداندن آن از `adb shell settings delete secure screensaver_components` استفاده کن.

تمرین آخر، بیلد نسخهٔ بعدی و نصب مستقیم روی نسخهٔ اول همراه با بررسی حفظ تنظیمات است. جابه‌جایی سریع فوکوس، وضعیت بیداری، 1080p و 4K و مسیر Next UI را پیش از انتخاب Home جدید در تنظیمات دستگاه امتحان کن.

## فایل‌های تغییرکرده

- `.github/workflows/build-apk.yml` برای ساخت، آزمون، امضا، بررسی گواهی و ABI و آپلود Artifacts.
- `launcher/app/build.gradle` برای بیلد بدون امضا در گردش کار و شمارهٔ نسخهٔ CI.
- `AndroidManifest.xml` و منابع `res/` برای مجوزهای Android 10، فونت‌ها، چیدمان، تنظیمات پیش‌فرض و تصویر داخلی.
- `MainActivity`، `AppAdapter`، `AppLibraryDialog` و `LastOpened` برای اتصال ویجت‌ها، داک، زمان استفاده و میانبر سیستم.
- `IranCalendar` و `IranWidgets` برای تاریخ‌ها، مناسبت‌ها، Bluetooth و آب‌وهوا، و `TscoWallpaper` و `DockDecoration` برای والپیپر و بلور کش‌شده.
- `ClockScene` و `dream_clock.xml` برای اسکرین‌سیور با دو تاریخ و حرکت آرام.
