# LixNet — An Abulix Project

VPN اندروید (۱۰ به بالا) بر پایهٔ موتور متن‌باز Lantern. مجوز: GPL-3.0.

## ساخت APK
1. همهٔ فایل‌ها (با پوشهٔ `.github`) را در یک مخزن گیت‌هاب بگذارید.
2. Actions ← LixNet Android Build ← Run workflow.
3. خروجی `LixNet-Universal-APK` را دانلود کنید (arm64 و ARMv7).

## فایل‌های گرفته‌شده از getlantern/lantern (کامیت 63ebe10)
`app/src/main/java/org/getlantern/lantern/service/*` و `utils/LocalResolver.kt` بدون تغییر؛
`LanternApp.kt` و `utils/Shims.kt` جایگزین‌های کوچک ما هستند.

## وضعیت
هنوز کامپایل و روی گوشی تست نشده است.
