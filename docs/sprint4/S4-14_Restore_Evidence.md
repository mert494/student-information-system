# NFR-AVAIL-01: Backup/restore kanıtı

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Ölçüm:** 26 Aralık 2026
**İsteyen:** Nurefşan (PO), [#65](https://github.com/mert494/student-information-system/issues/65#issuecomment-7964012330) ve [12 saatlik aralık değerlendirmesi](https://github.com/mert494/student-information-system/issues/65#issuecomment-8037378822)

**Sonuç:** Yedekler geri yüklenebiliyor; veri aynı kalıyor ve uygulamadan okunabiliyor. Altı denemede boş bir sunucudan doğrulanmış servise geçiş 8,6–23,7 saniye sürdü (hedef: en fazla 4 saat).

**Bu, izole ortamda ve sentetik veriyle alınmış teknik kanıttır.** Düzenli yedekleme henüz çalışmıyor. Operasyonel RPO/RTO kabulü için eksikler bölüm 6'da.

| İstenen | Kanıt | Durum |
| --- | --- | --- |
| Yedek zaman damgası | Altı yedeğin başlangıç ve bitiş saati (bölüm 1) | Var |
| Yedek sıklığı | 12 saatlik plan hazır, düzenli kayıt yok (bölüm 6) | **Yok** |
| Geri yükleme süresi | 8,6–23,7 sn (bölüm 1) | Teknik ölçüm var, gerçek kesinti tatbikatı **yok** |
| Veri bütünlüğü | Bütün tablolar kaynakla aynı (bölüm 2) | Var |
| Okunabilirlik | Üç rolle 70 okuma, hepsi kaynakla aynı (bölüm 3) | Var, sentetik hesaplarla |
| Ortam ve commit | Bölüm 5 | Var |

## 1. Zaman damgaları ve süreler

Her denemede yedek alındı, kaynak sunucu aniden durduruldu (`docker kill`), yeni ve boş bir PostgreSQL sunucusu açıldı ve yedek ona yüklendi. Süre, durdurma anında başlar. Yeni sunucudaki uygulamada sağlık kontrolü, giriş ve öğrencinin notları doğrulanınca biter.

| No | Veri | Yedek başlangıcı (UTC) | Bitişi | Veritabanı | Yedek dosyası | Yedek alma | Geri yükleme komutu | Doğrulanmış servise |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 200 öğrenci, 1.000 not | 2026-12-25 21:33:41 | 21:33:41 | 11 MB | 0,1 MB | 0,6 sn | 1,9 sn | 8,6 sn |
| 2 | 200 öğrenci, 1.000 not | 2026-12-25 21:34:01 | 21:34:02 | 11 MB | 0,1 MB | 0,6 sn | 2,0 sn | 9,0 sn |
| 3 | 10.000 öğrenci, 100.000 not | 2026-12-25 21:34:19 | 21:34:22 | 102 MB | 6,5 MB | 2,9 sn | 4,7 sn | 11,7 sn |
| 4 | 10.000 öğrenci, 100.000 not | 2026-12-25 21:34:45 | 21:34:48 | 102 MB | 6,5 MB | 2,9 sn | 4,9 sn | 12,0 sn |
| 5 | 50.000 öğrenci, 500.000 not | 2026-12-25 21:35:13 | 21:35:23 | 471 MB | 34,4 MB | 11,8 sn | 16,7 sn | 23,7 sn |
| 6 | 50.000 öğrenci, 500.000 not | 2026-12-25 21:36:03 | 21:36:16 | 471 MB | 34,4 MB | 11,8 sn | 16,1 sn | 23,0 sn |

- Saatler UTC'dir; Türkiye saati üç saat ileridedir. Her yedeğin saati kendi `meta.txt` dosyasında durur.
- **Süreye dahil olmayanlar:** kesintinin fark edilmesi, karar, yedeğin başka yerden getirilmesi, yeni makine hazırlığı.
- Süreler Windows saatiyle ölçüldü. Bu makinede WSL'in saati yaklaşık %8 yavaş ilerliyor ve ara sıra 2–3 saniye atlayarak düzeliyor. Yedek damgaları bu yüzden birkaç saniye sapabilir; 24 saatlik hedef için önemsizdir.

## 2. Veri bütünlüğü

Kaynak ve geri yüklenen veritabanı, yedek aracından bağımsız bir sorguyla karşılaştırıldı. Altı denemenin hepsinde sonuç aynı:

| Kontrol | Sonuç |
| --- | --- |
| Tablolar: satır sayısı ve içerik özeti | 13/13 aynı |
| Sahipsiz kayıt (yabancı anahtarlar) | 12 ilişkide 0 |
| Kimlik sayaçları | 11/11 aynı |
| Sütunlar, indeksler | 76/76 ve 25/25 aynı |
| Sahipler, yetkiler, roller, üyelikler | 27, 264, 6 ve 3 kayıt aynı |
| Audit koruması ve DDL koruması | Aynı, açık |
| Kısıtlar | 122 kısıtın 107'si aynı, 15'inde yalnızca metin farklı |

15 fark, PostgreSQL'in `CHECK` kurallarını geri yüklemede başka biçimde yazmasıdır. Araç, 25 `CHECK` kuralının hepsinin depodaki güvenilir manifestle aynı anlama geldiğini her geri yüklemede denetliyor ([#113](https://github.com/mert494/student-information-system/pull/113)). Altı denemede de geçti.

## 3. Okunabilirlik

Geri yüklenen veritabanıyla uygulama açıldı. Aynı istekler kesintiden önce kaynakta, sonra geri yüklenende yapıldı; yanıtlar birebir karşılaştırıldı.

| Rol | Okunan | İstek | Kayıt¹ | Kaynakla aynı |
| --- | --- | --- | --- | --- |
| ADMIN | Öğrenci, ders, açılan ders, bölüm, dönem, eğitmen | 9 | 11.625 | 9/9 |
| INSTRUCTOR | Kendi dersleri, öğrenci listeleri, notlar | 49 | 355 | 49/49 |
| STUDENT (iki hesap) | Kendi yayımlanmış notları, kayıtları | 10 | 44 | 10/10 |
| Yetkisiz istek (ADMIN ve STUDENT) | Reddedilmeli | 2 | — | 2/2, HTTP 403 |

¹ 10.000 öğrencilik ilk deneme. Altı denemenin her birinde 70 isteğin 70'i aynı sonucu verdi.

- **Notlar:** İki öğrenci toplam 18 yayımlanmış not gördü; değerler veritabanındakilerle aynı. 2 taslak not görünmedi. Düzeltme bekleyen 2 notta eski yayımlanmış değer göründü.
- **Oturum:** Kimliksiz istek ve kesintiden önceki token 401 aldı.
- **Yazma:** Yeni öğrenci eklendi ve sıradaki kimlik numarasını aldı.
- Uygulama yedi migration'ı doğruladı, yeniden migration çalıştırmadı.

## 4. Veri kaybı (RPO) denemesi

Kısaltılmış aralıkla denendi: kayıt eklenirken yaklaşık 15 saniyede bir yedek alındı, sonra sunucu aniden durduruldu.

| Yedek | Başlangıç (UTC) | Bitiş |
| --- | --- | --- |
| 1 | 21:36:54 | 21:36:55 |
| 2 | 21:37:09 | 21:37:10 |
| 3 | 21:37:26 | 21:37:26 |

| Durum | Ölçülen kayıp | Beklenen en fazla |
| --- | --- | --- |
| Son yedek kullanıldı | 13,8 sn | 14,6 sn |
| Son yedek yok, önceki kullanıldı | 28,6 sn | 29,4 sn |

Kayıp, son yedekten beri geçen süre kadardır. 12 saatte bir yedekle en fazla yaklaşık 12 saat olur ve 24 saatlik hedefe uyar. **Bu, düzenli yedeğin çalıştığını göstermez.**

## 5. Ortam ve commit

| Bileşen | Değer |
| --- | --- |
| Yedek aracı | [#106](https://github.com/mert494/student-information-system/pull/106), `b2ac4538a55ac36dac6a5e39e732f0098829534b` |
| Uygulama ve veritabanı şeması (V1–V7) | [#117](https://github.com/mert494/student-information-system/pull/117), `84f42c63193f6f4087d193c2f5bd6235f7d7cdd8`; backend bu commit'ten derlendi (655 birim testi geçti) |
| Manifest denetimi | [#113](https://github.com/mert494/student-information-system/pull/113), `5d9f7ddf31df9dcf8ec38a42395f84493986cc91` |
| Veritabanı | PostgreSQL 18.7, `postgres:18.7@sha256:64c8b0d3…a9328` |
| Makine | Windows 11, WSL2 Ubuntu 24.04, Docker 29.1.3, 12 işlemci |
| Veri | Tamamen sentetik; en büyüğü 500.000 not ve 1,5 milyon audit kaydı |

Üç kaynak da değiştirilmemiş, temiz checkout'tu. Uygulama, E2E testlerindeki gibi veritabanı yönetici hesabıyla açıldı; ayrı uygulama hesabı henüz manifestte yok ([plan](S4-14_Backup_Restore_Plan.md), bölüm 9).

**Kanıt dosyaları** Barış'ın makinesinde, `sis-po-evidence-20261226`: ölçümler, betikler, her yedeğin zaman ve özet kaydı. Dump, parola ve token içermez.

## 6. Operasyonel kabul için eksikler

| Eksik | Neye bağlı? |
| --- | --- |
| 12 saatte bir alınan yedeklerin kaydı | Zamanlama kararı (B-K4): Nurefşan, Mert |
| Yedeğin makine dışında ikinci kopyası | Yer kararı (B-K2): Mert, Arda |
| Saklama süresi | B-K3: Nurefşan, Arda. Önerim 7 gün |
| Gerçek kesinti tatbikatı (fark etme ve karar süresi dahil) | Gerçek hedef ortam (E3/E5): Mert |
| Gerçek hesapla giriş | Provisioning açılmadı: Mert, Arda |
| Bu sonuçların bağımsız doğrulanması | Ahmet. Aracın önceki sürümünü (`2b4022b`) [onayladı](https://github.com/mert494/student-information-system/pull/106#pullrequestreview-6510253691); manifest denetimi inceleme bekliyor |
