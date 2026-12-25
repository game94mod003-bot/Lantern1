# LixNet — An Abulix Project

VPN اندروید (۱۰ به بالا) بر پایهٔ موتور متن‌باز Lantern. مجوز: GPL-3.0.
فونت رابط: Vazirmatn (مجوز OFL، در `third_party/vazirmatn`).

## ساخت APK
1. همهٔ فایل‌ها (با پوشهٔ `.github`) را در مخزن گیت‌هاب بگذارید. پوشهٔ `app/libs` باید همراه `.gitkeep` باشد.
2. Actions ← LixNet Android Build ← Run workflow.
3. از خروجی `LixNet-Universal-APK` این دو فایل را بردارید:
   - `LixNet-arm64-release.apk` برای تقریباً همهٔ گوشی‌های چند سال اخیر (همین را نصب کنید)
   - `LixNet-armv7-release.apk` فقط اگر گوشی ۳۲بیتی خیلی قدیمی است و arm64 نصب نمی‌شود

هر APK فقط یک معماری دارد و کتابخانهٔ بومی فشرده است، برای همین از بستهٔ همه‌کارهٔ قبلی کوچک‌تر است.

## اتصال
سرویس همان ترتیب لنترن رسمی را می‌رود: بالا آوردن موتور، بعد `startVPN`. موفقیت یعنی خود موتور تونل را بالا آورده باشد. دیگر با یک تست جدا به گوگل تونل سالم بسته نمی‌شود.

## فایل‌های گرفته‌شده از getlantern/lantern (کامیت 63ebe10)
`app/src/main/java/org/getlantern/lantern/service/*` و `utils/LocalResolver.kt` بدون تغییر؛
`LanternApp.kt` و `utils/Shims.kt` جایگزین‌های کوچک ما هستند.
