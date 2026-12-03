# MHM — الكود المصدري (الإصدار 5.0)

تطبيق أندرويد (Java، بدون مكتبات خارجية) للتذكير بالدواء والفيتامينات والمراجعات، ومتابعة المخزون والوزن والضغط.

## البناء
```bash
./build.sh        # ينتج build/MHM.apk
```
يحتاج: Java 17+ و Python 3. الأدوات موجودة داخل مجلد `tools/` (aapt2، d8، apksigner، android.jar).

## مفتاح التوقيع — مهم جداً
- الملف: `tools/mhm-release.jks`
- الاسم المستعار (alias): `mhm`
- كلمة السر: `mhm2026key`

**احتفظ بهذا الملف في مكان آمن.** كل تحديث مستقبلي يجب أن يُوقَّع بنفس المفتاح حتى يُثبَّت فوق النسخة الحالية دون حذف البيانات.

## الملفات
| الملف | الدور |
|---|---|
| `Med.java`, `Appt.java`, `Health.java` | منطق المواعيد والمخزون والصحة (Java خالصة، مُختبرة) |
| `Store.java`, `Files.java`, `Backup.java` | الحفظ، الصور والتقارير، النسخ الاحتياطي |
| `RingService.java`, `AlarmReceiver.java`, `BootReceiver.java` | التنبيهات والرنين |
| `MainActivity.java` + `HealthTab` / `ApptsTab` / `FilesTab` / `MedCard` | الشاشة الرئيسية وأقسامها |
| `EditActivity`, `ApptActivity`, `ReportActivity`, `SettingsActivity`, `OnboardingActivity`, `AlarmActivity`, `PhotoActivity` | باقي الشاشات |
| `Pal.java`, `Ui.java` | الألوان (وردي/بنفسجي/فيروزي/أزرق، فاتح/داكن) وأدوات الواجهة |
| `Labs.java`, `LabsView.java`, `LabScanActivity.java`, `OcrEngine.java`, `assets/ocr/` | قراءة التحاليل على الهاتف (Tesseract + pdf.js) وتحليلها ومقارنتها |
| `PdfExport.java` | تقرير الضغط PDF بالإنجليزية |
| `test/` | اختبارات المنطق على الكمبيوتر |
