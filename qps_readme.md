# مصحف الشمرلي (m-qpc-shamarly)

مصحف الشمرلي - 521 صفحة مصحف كريم بصيغة PNG مع فهرس السور.

## المصادر

- **مثال صفحة**: https://tafsir.app/m-qpc-shamarly/81/2

---

## هيكل الملفات

```
m-qpc-shamarly/
├── imgs/
│   ├── 1.png
│   ├── 2.png
│   └── ... (521.png)
├── shamarly_manual_index.json
└── README.md
```

---

## استخدام CDN

### صور الصفحات - روابط مباشرة

**من الموقع الأصلي:**
```
https://tafsir.app/scans/m-qpc-shamarly/1.png
https://tafsir.app/scans/m-qpc-shamarly/521.png
```

**باستخدام jsDelivr CDN:**
```
https://github.com/quran8vs/m-qpc-shamarly/raw/main/imgs/1.png
https://github.com/quran8vs/m-qpc-shamarly/raw/main/imgs/100.png
https://github.com/quran8vs/m-qpc-shamarly/raw/main/imgs/521.png
CDN no working , file LFS 
https://cdn.jsdelivr.net/gh/quran8vs/m-qpc-shamarly@main/imgs/1.png
https://cdn.jsdelivr.net/gh/quran8vs/m-qpc-shamarly@main/imgs/100.png
https://cdn.jsdelivr.net/gh/quran8vs/m-qpc-shamarly@main/imgs/521.png
```

---

### ملف JSON للفهرس

```json
[
    {
        "id": 1,
        "name_ar": "الفاتحة",
        "start_page": 1,
        "end_page": 2
    },
    {
        "id": 2,
        "name_ar": "البقرة",
        "start_page": 2,
        "end_page": 41
    },
    {
        "id": 3,
        "name_ar": "آل عمران",
        "start_page": 41,
        "end_page": 63
    }
    // ... باقي السور (114 سورة)
]
```

**جلب ملف JSON من CDN:**

```javascript
// استخدام jsDelivr
const quranDb = await fetch('https://cdn.jsdelivr.net/gh/quran8vs/m-qpc-shamarly@main/shamarly_manual_index.json').then(res => res.json());

// أو استخدام GitHub Raw
const quranDb = await fetch('https://raw.githubusercontent.com/quran8vs/m-qpc-shamarly/main/shamarly_manual_index.json').then(res => res.json());
```

---

## مثال كامل (JavaScript)

```javascript
// === مصحف الشمرلي ===

const CDN_BASE = 'https://cdn.jsdelivr.net/gh/quran8vs/m-qpc-shamarly@main';
const JSON_URL = `${CDN_BASE}/shamarly_manual_index.json`;

let quranDb = [];
let currentPage = 1;
const maxPage = 521;

// جلب فهرس السور
async function loadIndex() {
    quranDb = await fetch(JSON_URL).then(res => res.json());
}

// عرض صفحة
function showPage(pageNum) {
    const img = document.getElementById('quranImg');
    img.src = `${CDN_BASE}/imgs/${pageNum}.png`;
    currentPage = pageNum;
}

// التنقل
function nextPage() {
    if (currentPage < maxPage) showPage(currentPage + 1);
}

function prevPage() {
    if (currentPage > 1) showPage(currentPage - 1);
}

// البحث عن صفحة السورة
function getSurahPage(surahId) {
    return quranDb.find(s => s.id === surahId)?.start_page;
}

// تهيئة
loadIndex();
```

---

## معلومات
 
- **عدد الصفحات**: 521 صفحة
- **عدد السور**: 114 سورة
- **الموقع**: https://tafsir.app/m-qpc-shamarly/81/2
