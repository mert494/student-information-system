# Sprint 4: Deployment ön koşulları ve geri dönüş

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 25 Aralık 2026
**Durum:** Hazırlık. **Deployment yapılmadı ve sistem deployment için henüz hazır değil.** Gerçek kaynak oluşturma, provisioning CLI, production migration ve deployment için Mert'in ayrı onayı gerekir.
**İlgili Issue:** [TODO]

Buradaki sonuçlar izole test projelerinden ve sentetik veriden geliyor. Kullanılan birleşik kaynak yalnızca yerelde oluşturuldu; içindeki commit'ler [hosted Playwright belgesinin](S4-06_Hosted_Runner_Evaluation.md) 8. bölümünde.

## 1. Ön koşullar

| No | Koşul | Bugünkü durum | Kim |
| --- | --- | --- | --- |
| D1 | Birleşik kaynak tek bir SHA olarak yayımlanır, CI'ı geçer | Nihai aday [#117](https://github.com/mert494/student-information-system/pull/117) (`84f42c6`), CI 15/15; Arda ve Ahmet kendi kapsamlarında onayladı. Draft, merge onayı yok | Mert |
| D2 | INACTIVE derste 403 kuralı bu kaynakta olur; #110 düzeltmesi kabul edilir | Tamam: kural adayda ([#111](https://github.com/mert494/student-information-system/pull/111)), #110 düzeltmesi [#113](https://github.com/mert494/student-information-system/pull/113)'te; ikisini de Arda ve Ahmet onayladı | — |
| D3 | Aynı SHA ile hosted Playwright koşusu geçer | NOT RUN. Arda [#118](https://github.com/mert494/student-information-system/pull/118) `43e89ef` için [değişiklik istedi](https://github.com/mert494/student-information-system/pull/118#issuecomment-8099818406) | Mert (yama), Barış, Arda |
| D4 | Backend imajı bu kaynaktan derlenir | `84f42c6`'dan derlendi ve çalıştı, 52/52 ([rapor](S4_Final_Candidate_Quality_Report.md)). #117'de `*.ts` düzeltmesi var. Aynı düzeltme #78'de yayımlandı (`033c404`), incelemesi bekleniyor (U1) | Arda, Ahmet |
| D5 | Hedef kaynaklar oluşturulur ve değerleri onaylanır (E3, E5) | Onay bekliyor | Mert, Arda |
| D6 | Uygulama superuser olmadan çalışır | Denendi, çalışıyor. İki hesaplı düzen [onaylandı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763); fingerprint kaynağı uygulama hesabını henüz tanımıyor (U4) | Arda, Mert |
| D7 | İlk ADMIN hesabı açılır | Provisioning CLI kapalı. Boş bir veritabanında hesap yoktur, kimse giriş yapamaz | Mert, Arda |
| D8 | Yedeğin makine dışında ikinci kopyası olur, yedekleme sorumlusu bellidir | B-K2 ve B-K4 açık | Mert, Arda, Nurefşan |
| D9 | Sunucu dışarıdan erişilecekse HTTPS kurulur | nginx yalnızca HTTP dinliyor. Yalnızca yerel demoda gerekmez | Mert, Arda |
| D10 | Deployment onayı verilir | Yok | Mert |

## 2. Provada bulunan uyumsuzluklar

Ürün kodu ve Compose dosyası değiştirilmedi; düzeltmeler yalnızca yerel kopyada denendi.

| No | Sorun | Denenen çözüm | Karar |
| --- | --- | --- | --- |
| U1 | #78 ve #83'teki `backend/Dockerfile`, Grade içeren kaynaktan imaj üretemiyor. Sözleşme testi `frontend/src/api/gradeContract.ts` dosyasını arıyor, Dockerfile yalnızca `sis.ts` dosyasını kopyalıyor | Tek satır: `COPY --from=frontend_contract *.ts /workspace/frontend/src/api/`. Ayrıntı aşağıda | Mert bu biçimi seçti; #78'de yayımlandı (`033c404`). Arda #117'deki aynı satırı [onayladı](https://github.com/mert494/student-information-system/pull/117#issuecomment-8073592077), #78'in yeni HEAD'i inceleme bekliyor |
| U2 | `compose.yaml` PostgreSQL'i `127.0.0.1:5432` üzerinden açıyor. S4-04 hedef denetimi (`s404_resource_witness.py`) açık port görünce hedefi reddediyor | Ek Compose dosyasında `ports: !reset []`; port kapandı, sistem çalıştı | Arda kapalı portu [doğru buldu](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763) |
| U3 | Compose'un varsayılan veritabanı kullanıcısı `sis_local`. #101'in sabit güvenlik kaydı `postgres` adlı bootstrap kullanıcısını bekliyor | S4-04 hedefinde `POSTGRES_USER=postgres` | Arda bu hesabı yalnızca kurulum ve yönetim için [kabul etti](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763) |
| U4 | Uygulama ve Flyway aynı hesabı kullanıyor; Compose'da bu hesap superuser | `SPRING_FLYWAY_USER` ve `SPRING_FLYWAY_PASSWORD` ile iki ayrı, superuser olmayan hesap. Kod değişmeden çalıştı | [Onaylandı](https://github.com/mert494/student-information-system/pull/91#issuecomment-8073592763), şartları [envanterin](S4-04_Resource_Inventory.md) 10. bölümünde |

**U1 ayrıntısı, 25 Aralık:** Düzeltme commit'i `033c4046969ac3d83c699634ac45fb3e5b857dc7`, 25 Aralık'ta #78'e gönderildi (CI 12/12) ve #83 ile çakışmadan birleşir. [#112](https://github.com/mert494/student-information-system/pull/112) aynı satırı `gradeContract.ts` adıyla çözüyor; iki değişiklik **aynı satırda çakışır**, yalnızca biri alınmalıdır. #78 seçildiği için #112'ye gerek kalmadı.

**#117 ile karşılaştırma:** #117 aynı satırı geçici olarak taşıyor. İki `backend/Dockerfile` byte düzeyinde aynıdır (SHA-256 `e739d9e7…`), bu yüzden bu dosyada çakışma çıkmaz ve satır ikinci kez eklenmemelidir. #78 ile #117 birleştirilirse yalnızca `S4-03_RUNTIME.md` ve `frontend/nginx.conf` dosyalarında, düzeltmeden bağımsız eski iki çakışma kalır.

| Kaynak | Dockerfile | İmaj derlemesi |
| --- | --- | --- |
| Birleşik kaynak ve #83 | Değişmemiş | **Başarısız:** `NoSuchFile ../frontend/src/api/gradeContract.ts` |
| Aday #116 (`56f9962`) | `*.ts` | Başarılı; 655 birim, 5 HTTP, 7 sözleşme, 1 koruma testi |
| Aday #116 | #112'deki gibi iki ayrı satır | Başarılı; aynı test sayıları |
| #78 (`05090da`) ve #78 + #83 | `*.ts` | Başarılı; 532 birim, 5 HTTP, 5 sözleşme, 1 koruma testi |
| Bugünkü #83 | `sis.ts gradeContract.ts` | **Başarısız:** `gradeContract.ts` bu kaynakta yok |

Son satır yüzünden `*.ts` seçildi: #78'de bugün de, Grade kaynağıyla birleşince de derlenir.

**Wildcard kapsamı:** Yalnızca `frontend/src/api` klasöründeki `.ts` dosyaları kopyalanır: #78'de 4, adayda 8 dosya. Alt klasör yoktur ve alt klasörler zaten kopyalanmaz. Dosyalar depoda herkese açıktır; içlerinde yalnızca sahte test değerleri var. Kopyalama yalnızca derleme aşamasındadır, son imajda `.ts` dosyası yoktur. Yan etkisi: bu klasördeki her değişiklik backend derleme cache'ini geçersiz kılar.

**Değişmeyenler:** Eski ve yeni Dockerfile ile üretilen imajların ayarları (kullanıcı `10001`, port, healthcheck, başlatma komutu) ve JAR içeriği birebir aynı (#78'de 373, adayda 433 girdi). Hiçbir test atlanmadı. `*.ts` ile üretilen imaj ayrıca çalıştırılmadı.

**U4 ayrıntısı:** Aşağıdaki ilk denemede migration hesabı şemanın doğrudan sahibiydi. Onaylanan düzende sahip, giriş yapamayan ayrı bir roldür; bu düzen de denendi ve çalıştı ([envanter](S4-04_Resource_Inventory.md), bölüm 10). İlk denemede uygulama hesabı yalnızca okuma ve yazma yetkiliydi. Uygulama hesabı tablo oluşturamadı, `grade` tablosunu doğrudan okuyamadı ve `grade_audit` kaydı silemedi. Tablo yetkileri verilmeden önce `/health` 200 dönerken giriş 500 verdi. Bu yüzden **`/health` tek başına yeterli bir kontrol değildir**; gerçek bir giriş de denenmelidir.

## 3. Deployment sırası

Onay geldiğinde uygulanır. Bugün hiçbiri işaretli değil.

**Önce**

- [ ] D1–D10 tamam, onayın bağlantısı kayıtlı
- [ ] Çalışan kaynak listesi ve önceki imajların image ID'leri kayıtlı
- [ ] Yeni imajlar onaylı SHA'dan derlendi, image ID'leri yazıldı
- [ ] Parolalar ve JWT anahtarı depo dışında, 600 izinli dosyada
- [ ] Var olan veritabanı varsa yeni yedek alındı, `verify` geçti, ikinci kopya makine dışında
- [ ] Geri dönüş kararını verecek kişi ve en geç karar saati yazıldı

**Sırasında**

- [ ] Provisioning veya başka bir migration çalışmıyor
- [ ] Yeni sürüm başlatıldı; logda beklenen migration sayısı var, hata yok

**Sonra**

- [ ] Ana sayfa 200, `/healthz` 200, kimliksiz `/api/v1/students` 401
- [ ] Gerçek giriş: STUDENT kendi yayımlanmış notunu görüyor, ADMIN not ekranına 403 alıyor
- [ ] PostgreSQL portu dışarı açık değil
- [ ] İlk yedek alındı ve `age` geçti
- [ ] Commit SHA, image ID, başlangıç ve bitiş saati, kontrol sonuçları kaydedildi

## 4. Geri dönüş

| Yol | Ne zaman | Ne olur? | Ölçülen süre |
| --- | --- | --- | --- |
| **A. Önceki imaj, aynı veritabanı** | Yeni sürüm hatalı, veri sağlam | Veri korunur. Önceki sürümde not ekranları çalışmaz; notlar veritabanında kalır | 16,6 sn |
| **B. Yedek ve önceki imaj** | Veri bozuldu veya şema geri alınmalı | Yedekten **sonraki kayıtlar kaybolur** | 11,0 sn (V6 yedeği) |
| **C. Düzeltilmiş yeni sürüm** | Migration yarıda kaldı, uygulama açılmıyor | Hatalı migration kendiliğinden geri alınır, önceki migration'lar kalır | 6,3 sn |

Süreler küçük veriyle ve betikle ölçüldü; hatanın fark edilmesi ve karar verilmesi dahil değil.

**Kurallar**

- Önce A denenir. B veri kaybettirdiği için Mert ve Nurefşan'ın kararıyla yapılmasını öneriyorum.
- Yedek her zaman **yeni** bir veritabanına yüklenir. Sorunlu veritabanı inceleme için saklanır. Komutlar [runbook](S4_Docker_Runbook.md) bölüm 6'da.
- B'den sonra JWT anahtarı değiştirilir.
- Flyway `clean` ve `repair`, `down -v` ve volume silme kullanılmaz.
- Önceki sürüm migration kilidini tanımaz. A uygulanırken provisioning veya migration çalıştırılmaz.

**Provada görülenler**

| Deneme | Sonuç |
| --- | --- |
| V6'dan V7'ye geçiş (10.000 öğrenci, 100.000 ders kaydı) | 6,4 sn; eski tabloların içeriği değişmedi |
| A: önceki sürüm, V7 veritabanı | Açıldı. Giriş ve öğrenci okuma 200, not adresi 403. Geçişten sonra eklenen öğrenci ve not duruyor |
| A'dan sonra yeniden yeni sürüm | Açıldı, notlar okunuyor |
| B: geçiş öncesi yedek ve önceki sürüm | İçerik geçiş öncesiyle aynı; sonradan eklenen öğrenci yok (beklenen) |
| C: bilerek bozulmuş ek migration | Uygulama açılmadı. V7 kaldı, bozuk migration iz bırakmadı; düzgün sürümle açıldı |
| İmajlardan tüm sistem | Boş veritabanıyla 24,3 sn'de açıldı; nginx üzerinden giriş ve not okuma çalıştı |
| Tüm sistemde yedekten dönüş | Durdurmadan doğrulanmış servise 26,2 sn; eski token 401 |

## 5. Günlük kontrol

| Kontrol | Beklenen | Sorun varsa |
| --- | --- | --- |
| Container'lar | Üçü de `healthy` | Runbook bölüm 7 |
| `sis_backup.sh age` | Son geçerli yedek 12 saatten yeni | Hemen elle yedek al |
| Yedek diski | En az iki yedeklik boş yer | Mert'e bildir; yedek silme kararı ortak verilir |
| Backend logu | Yeni `ERROR` yok | Saati ve satırı kaydet, Mert'e bildir |

## 6. Sınırlar

- Gerçek sunucuda deneme yok.
- A yolunda önceki sürümün yazma işlemi olarak yalnızca giriş (oturum kaydı) denendi.
- DDL koruması kuruluyken sürüm geçişi denenmedi.
- V7'den sonra yeni bir migration eklenirse geri dönüş provası tekrarlanmalıdır.

**Kanıt:** Barış'ın makinesinde `sis-ops-evidence-20261225` (depoda değil; dump, parola ve token içermez).
