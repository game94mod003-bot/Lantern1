# LixNet — An Abulix Project

VPN اندروید (۱۰ به بالا) بر پایهٔ موتور متن‌باز Lantern. مجوز: GPL-3.0.

## ساخت APK
1. همهٔ فایل‌ها (با پوشهٔ `.github`) را در مخزن گیت‌هاب بگذارید. پوشهٔ `app/libs` باید همراه `.gitkeep` باشد.
2. Actions ← LixNet Android Build ← Run workflow.
3. خروجی `LixNet-Universal-APK` را دانلود کنید (arm64 و ARMv7).

ساخت موتور، فایل `liblantern.aar` را بعد از `mkdir` داخل `app/libs` کپی می‌کند. بدون این پوشه، بیلد با خطای `cp: ... Not a directory` قطع می‌شد.


## فایل‌های گرفته‌شده از getlantern/lantern (کامیت 63ebe10)
`app/src/main/java/org/getlantern/lantern/service/*` و `utils/LocalResolver.kt` بدون تغییر؛
`LanternApp.kt` و `utils/Shims.kt` جایگزین‌های کوچک ما هستند.

## وضعیت
هنوز کامپایل و روی گوشی تست نشده است.
