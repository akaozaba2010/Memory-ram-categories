# فئات الذاكرة والرام — APK

- APK v1.2: `~/workspace/your_files/memory-ram-categories-v1.2.apk` (153KB, also copied over `memory-ram-categories.apk`); v1.1 kept alongside.
- Package: `com.kazaba.memoryram`, versionCode 3, versionName 1.2, minSdk 26, targetSdk 34, INTERNET permission (phone images only)
- Signed with the same debug/development key as v1.0 (keystore preserved at `~/workspace/memory-ram-apk/debug.keystore`, outside `build/`), apksigner v2+v3 verified, aapt2 badging checked. Not tested on a physical phone.

## v1.2 UI redesign + phone images (2026-12-28, user: «احتاج نسخة بوجهه وستايل جميل وترتيب أفضل وتنظيم» + «لاتوجد مشكلة إذا التطبيق يعمل ب انترنت ويعرض صورة كل هاتف»)
- New Arabic RTL UI: navy/teal header with stat pills, bottom tabs (الفئات / الشرائح / البحث / إضافاتي), visual selector chips (popular categories with counts, storage, RAM; chip type/capacity), brand/manufacturer spinners with counts, card lists grouped by brand (phones) and manufacturer (chips) with badges (variant, type, storage+RAM, مدمج/منفصل, balls), unified search tab with quick examples, my-additions tab (local phones/chips + recorded board chips, delete from item dialog), chip dialog copy-code button, phone dialog grouped مدمج/منفصل matching chips. «غير مؤكدة» fitment wording kept. Data unchanged (`data.json` md5 1107e63587200a1cc44e3fef0b8e3ed5): 6,002 phones, 176 categories, 772 chips.
- Phone images: GSMArena CDN `https://fdn2.gsmarena.com/vv/bigpic/<slug>.jpg`. Every mapped slug was verified live (HEAD 200 + image content type) on 2026-12-28: **4,715 / 6,002 phones (78.6%)** have a verified image URL in `assets/images.json` (source map `data/image_slugs.json`); the rest show an elegant brand-initial placeholder. Some images are a close sibling variant (e.g. Galaxy A15 shows the A15 5G photo). Images load async with memory + disk cache (`cache/phone_images/`); core data/search work fully offline, internet is only for images. INTERNET permission added.
- Signed with same key as v1.0/v1.1 (cert SHA256 B1:82:64:4F:...:EA:27), installs as update. apksigner v2+v3 verified, aapt2 badging checked. Not tested on a physical phone. UI preview mockups (drawn, not screenshots): `preview-v1.2-categories.png`, `preview-v1.2-chips.png`.

## v1.1 chip fix (2026-12-28, user: «اسماء الشرايح مخبوصه ومكرره و ذواكر micron و jz مش موجوده» + «ضيف جميع اسماء الشرايح المستخدمه في جميع الهواتف وتأكد منها تكون صحيحة»)
- Root cause of missing Micron: chip loading stopped at the first row with null storage (id 81), so only ~80 chips loaded and no Micron/JZ ever showed. Loading is now per-row fault-tolerant and storage is filled from the part code.
- Removed 9 garbage/mangled rows (description-as-code rows; KM8F800JA/JM/MM missing '1' duplicates; KMDV6001DM(DA)-B620; H9QT1GGBN6*129). Normalized mfr (SK hynix/Micron), type (MCP->eMCP/uMCP), tech strings; unified display: code / mfr • type • storage+RAM (مدمج/منفصل) • tech • DRAM • balls; chip search matches code+mfr+type+tech (searching "Micron" or "JZ" works); suffix variants explained in chip dialog instead of looking like duplicates.
- JZ = Micron's short FBGA marking printed on the package, not a separate company. Added 197 JZ codes from MIC Solutions Micron list (https://www.micsolutions.app/ic/brand/micron/) + JZ015/JZ097/JZ220 cross-checked; balls/DRAM only where cross-checked.
- Expanded verified coverage to 772 chips: Micron 260, Samsung 166, Kioxia/Toshiba 80, SK hynix 63, SanDisk 59, BIWIN 38, YMTC 32, Foresee 26, Kingston 22, Kimtigo 7, Rayson 7, Hosin 6, Core Storage 3, XBSTOR 3. By type: eMMC 300, UFS 183, eMCP 169, uMCP 120.
- Sources: MIC Solutions / Mobile IC Checker IC-code references, manufacturer catalogs/datasheets (Kioxia, SanDisk/WD via Mouser/Avnet, Longsys/Foresee, BIWIN, Kingston), distributor listings. Not absolute completeness: no verified YMTC eMCP/uMCP, SanDisk uMCP, Kingston/Rayson/Kimtigo UFS/uMCP, or Kioxia eMMC >128GB codes were found; disputed codes (e.g. SDADA4DR-64G) were excluded.
- `clean_chips.py` documents the cleaning + JZ list. Phones unchanged: 6,002.
- Chip-to-model fitment is still NOT documented per model: app shows category-matching chips labelled «غير مؤكدة».

## Rebuild
`~/workspace/memory-ram-apk/build.sh` (manual aapt2 → javac → d8 → zipalign → apksigner, toolchain borrowed from `~/workspace/ak-check/tools`).
