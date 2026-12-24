# Sprint 4: Operasyon durumu, 25 Aralık 2026

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD

| Teslim | Durum | Belge veya kanıt | Bekleyen |
| --- | --- | --- | --- |
| S4-04 kaynak envanteri | Arda E1–E6'yı [değerlendirdi](https://github.com/mert494/student-information-system/pull/92#pullrequestreview-6485436019), onaylı hedef yok | [Envanter](S4-04_Resource_Inventory.md) | E3 ve E5: kaynakların oluşturulması için izin ve gerçek değerler |
| S4-04 E6 migration kilidi | Windows düzeltmesi (F103-1) #108'e alındı. Arda [onayladı](https://github.com/mert494/student-information-system/pull/108#issuecomment-8047420727); Ahmet Windows PostgreSQL 18.7'de bağımsız olarak [doğruladı](https://github.com/mert494/student-information-system/pull/108#pullrequestreview-6501462846) | [#103](https://github.com/mert494/student-information-system/pull/103), [#108](https://github.com/mert494/student-information-system/pull/108) | Nihai birleşik kaynakta doğrulama; merge izni yok |
| #83 runtime QA paketi | Tamam; Ahmet ve Arda `56fd54a` için onayladı | [Yorum](https://github.com/mert494/student-information-system/pull/83#issuecomment-7963646045), [ZIP](https://github.com/mert494/student-information-system/pull/83#issuecomment-7963940316) | Merge kararı (#78'e bağlı) |
| Backup/restore | Prova: belgelenmiş bir istisnayla 29/29 (ilk sonuç 28/29). Araç: 16/16 iki koşu, QA düzeltmelerinden sonra 14/14 | [Plan](S4-14_Backup_Restore_Plan.md), bölüm 8 ve 9 | Ahmet araçları ve kanıtı [onayladı](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6481227810), Arda kısıt istisnasını [kabul etti](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6485565800). Kalan: B-K2–B-K5. V7 aracı [#106](https://github.com/mert494/student-information-system/pull/106)'da, kısıtların anlam denetimi [#110](https://github.com/mert494/student-information-system/pull/110)'da; Ahmet ikisini de onayladı ([#106](https://github.com/mert494/student-information-system/pull/106#pullrequestreview-6501463634), [#110](https://github.com/mert494/student-information-system/pull/110#pullrequestreview-6501463471)), Arda #110 için [değişiklik istedi](https://github.com/mert494/student-information-system/pull/110#issuecomment-8047422275) |
| SonarQube | İlk yerel analiz 23 Aralık'ta yapıldı, raporu henüz yayımlanmadı. Final SHA **NOT RUN** | [Plan](S4_SonarQube_Community_Build_Plan.md) | S3 ve S5 [karara bağlandı](https://github.com/mert494/student-information-system/pull/91#pullrequestreview-6485565800). Sırada: Barış, raporun yayımlanması |
| Hosted Playwright | Workflow hazır, yerel prova geçti; hosted koşu **NOT RUN** | [Hazırlık](S4-06_Hosted_Runner_Evaluation.md) | Mert: nihai birleşik kaynağın SHA'sı. Arda: yapılandırma |
| Docker runbook | Taslak hazır | [Runbook](S4_Docker_Runbook.md) | #78 kabulü |

## CI ve Maven cache

`develop` `2df1fa1`, [koşu 50857024573](https://github.com/mert494/student-information-system/actions/runs/50857024573): 12/12 job başarılı. Job loglarında kontrol edildi:

- Backend unit ve 8 PostgreSQL job'ının **9'unda da** Maven cache'i tam anahtarla geldi (`…1d423e04…`). Maven Wrapper cache'i 9/9, npm cache'i 1/1.
- 10 artifact var; 20 Ocak 2027'ye kadar saklanıyor.

Böylece #82'deki cache düzeltmesi, merge sonrası ikinci `develop` koşusunda doğrulandı. `pom.xml` veya Wrapper ayarı değişirse anahtar da değişir ve ilk koşu cache'siz olur. Açık PR'lardan yalnızca #89 bu dosyaları değiştiriyor.

## Açık PR'lar

| PR | Head | CI | Not |
| --- | --- | --- | --- |
| #78 | `05090da` | 12/12 | Draft. Bu SHA için Ahmet'in incelemesi ve Arda'nın onayı yok; Ahmet'in tek incelemesi eski `e692c23` için. Gerçek hesapla giriş S4-04'ü bekliyor |
| #83 | `56fd54a` | 12/12 | Draft, #78'in branch'ine açık. [Ahmet](https://github.com/mert494/student-information-system/pull/83#pullrequestreview-6468152491) ve [Arda](https://github.com/mert494/student-information-system/pull/83#pullrequestreview-6485565407) onayladı |
| #81 | `4c99646` | 12/12 | Draft, Arda ve Ahmet onayladı (yalnızca sentetik harness). Yerine #95 (`24b0de3`) geçti |
| #80 | `4c4bbcd` | **10/12** | `application-persistence-it` ve ona bağlı `CI result` başarısız. Neden: Failsafe 3.6.1 indirilirken Maven Central 429 verdi (18 Aralık, eski cache anahtarı `5691e919…`). #82 bu sorunu `develop`'ta çözdü; #80 güncel `develop` ile yeniden koşmalı |

#78, #80, #81 ve #83 `develop`'un 8 commit gerisinde ve #82'deki cache düzeltmesini içermiyor. Güncellenirlerse SHA değişir; SHA'ya bağlı onayların ve runtime kanıtlarının yeniden değerlendirilmesi gerekir. CI, Docker imajlarını build etmiyor.

## Final SHA belli olunca

1. 12 job'ın sonucu, cache satırları ve artifact'ler aynı yöntemle kontrol edilir.
2. Runtime kontrolleri final SHA'nın imajlarıyla tekrarlanır.
3. Gerçek hesapla giriş, rol ve kayıt okuma kontrolleri S4-04 onayından sonra yapılır.
