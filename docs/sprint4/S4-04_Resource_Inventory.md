# Sprint 4: S4-04 için izole demo/test kaynak envanteri

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 22 Aralık 2026, 24 Aralık'ta güncellendi
**Durum:** Arda E1–E6'yı [değerlendirdi](https://github.com/mert494/student-information-system/pull/92#pullrequestreview-6485436019). Onaylanmış bir hedef henüz **yok**; E3 ve E5'in gerçek değerleri bekleniyor.
**İlgili Issue:** [TODO]

İlk sürüm 22 Aralık'ta `develop` `2df1fa1` incelenerek yazıldı. S4-04 kodu bugün [#101](https://github.com/mert494/student-information-system/pull/101) (`8159288`) ve [#103](https://github.com/mert494/student-information-system/pull/103) içinde. Provisioning CLI kapalıdır; bu belge onu açmaz.

## 1. Altı değer ve kararlar

| No | Arda'nın kararı | Kalan |
| --- | --- | --- |
| E1, E2 | Yalnızca hedef etiketi olarak kabul; E3 ve E5 olmadan geçerli değil | Yok |
| E3 | Dörtlü kontrol zorunlu: veritabanı adı, `system_identifier`, sürüm `180007`, recovery kapalı | Yeni sunucunun gerçek değeri ve bağımsız kanıtı |
| E4 | V1–V6 checksum'ları kabul. [V7 kararı](https://github.com/mert494/student-information-system/pull/101#issuecomment-8009235995): V1–V7 ve v2 güvenlik fingerprint'i | Fingerprint'in son kabulü. Hesap superuser olamaz |
| E5 | Yeni proje, volume ve ağ şartı kabul; PostgreSQL portu dışarı açılmaz | Kaynakların oluşturulması ve kaydı (bölüm 7) |
| E6 | Host kilidi, backend'i durdurma ve oturum sayma **tek başına reddedildi** | [Kesin karar](https://github.com/mert494/student-information-system/pull/103#issuecomment-8009809362): Flyway ve provisioning aynı exclusive kilidi alır. Kod #103'te ve #108'de; Arda [#108'i onayladı](https://github.com/mert494/student-information-system/pull/108#issuecomment-8047420727) (CLI ve merge izni değildir) |

İlk öneri kayıt olarak aşağıda duruyor:

| No | Konu | Önerilen değer | Dayanak |
| --- | --- | --- | --- |
| E1 | Canonical JDBC hedefi | `jdbc:postgresql://postgres:5432/sis_candidate`, parametresiz, birebir karşılaştırma | PR #78'deki Compose yapılandırması |
| E2 | Veritabanı adı | `sis_candidate` | Aynı |
| E3 | Sunucu kimliği | `pg_control_system()` içindeki `system_identifier`. Ek olarak sürüm `180007`, `pg_is_in_recovery()` = false ve volume adı | Bölüm 2 |
| E4 | Şema | `current_schema()` = `public`; şemalar tam olarak `public,sis_technical`; Flyway V1–V6'nın checksum'ları bölüm 3'teki gibi ve hepsi başarılı | Bölüm 3 |
| E5 | İzolasyon | Yalnızca S4-04 için açılan yeni bir Compose projesi | Bölüm 4 |
| E6 | Eşzamanlı işlemlerin dışlanması | Backend durdurulur, proje kilidi alınır, başka oturum olmadığı doğrulanır | Bölüm 5 |

## 2. JDBC adresi neden tek başına yetmez?

`postgres` adı her Compose projesinde o projenin kendi veritabanına gider. İki prova projesinde denedim: JDBC adresi ve veritabanı adı aynı, `system_identifier` farklıydı. Yanlış sunucuyu ayırt eden değer budur.

| Durum | `system_identifier` |
| --- | --- |
| Durdurma/başlatma veya aynı volume ile container'ı yeniden oluşturma | Aynı kalır (17 Aralık'ta denendi) |
| Yeni volume ile yeni sunucu | Değişir (denendi) |
| Aynı sunucuda ikinci bir veritabanı | Aynıdır; bu yüzden E2 de gerekir |
| Volume'un dosya düzeyinde kopyası | Aynı kalması beklenir (denenmedi); bu yüzden volume adı da kontrol edilir |

Değer, sunucu ilk oluşturulduğunda belirlenir. Bu yüzden **önceden yazılamaz**: proje onayla oluşturulur, değer okunur, Arda onaylar, ondan sonra allowlist'e girer. Bu bir sır değildir. Okumak için superuser yetkisi gerekmez.

## 3. Beklenen Flyway geçmişi

| Sürüm | Checksum |
| --- | --- |
| V1 | `1542557277` |
| V2 | `-582323256` |
| V3 | `-599654467` |
| V4 | `577016984` |
| V5 | `768145596` |
| V6 | `991656864` |
| V7 (#94, henüz `develop`'ta değil) | `-1841633285` |

V1–V6 değerleri `56fd54a` backend'inin kurduğu veritabanından okundu. Migration dosyaları `develop` `2df1fa1` ile aynı. V7 dahil yedi değer 24 Aralık'ta #103'ün Grade testinin kurduğu veritabanından yeniden okundu ve #101'deki sabit listeyle aynı. Yeni bir migration eklenirse liste yeniden onaylanmalıdır.

## 4. İzolasyon sınırları

| Konu | Sınır |
| --- | --- |
| Proje | `sis-s4-04-<ilk 7 hane SHA>`. Bu adda bir kaynak varsa durulur |
| Volume ve ağ | Yalnızca projenin kendi volume'u ve ağı |
| Veri | Yalnızca sentetik demo/test verisi |
| PostgreSQL portu | Host'a açılmaz |
| HTTP | Gerekirse yalnızca `127.0.0.1:18084` (bölüm 9) |
| İmajlar | Onaylanan SHA'dan, immutable image ID ile |
| Parola ve JWT anahtarı | Depo dışında, 600 izinli özel dosyada; belgeye, mesaja ve kanıta yazılmaz |
| Yasak işlemler | `down -v`, `prune`, volume silme, Flyway `clean`/`repair`, var olan hesabın parolasını değiştirme |

**Hedef olarak kullanılmayacaklar:** S4-03-B, #83 ve S4-14 için açılan `sis-s4-03b-*`, `sis-s4-83-*` ve `sis-s4-14-*` projeleri ile makinedeki diğer bütün veritabanları.

## 5. Eşzamanlı deployment ve migration'ın dışlanması

**Güncel durum:** Arda bu bölümdeki sırayı tek başına yeterli bulmadı. Dışlamayı artık #103'teki exclusive kilit sağlar. Aşağıdaki betik yalnızca ek bir operasyonel kontroldür.

Backend her açılışta Flyway çalıştırıyor. Yani backend'i başlatmak da bir migration işlemidir. Önerilen sıra:

1. Projenin backend ve frontend container'ları durdurulur.
2. Proje başına bir host kilidi (`flock`) alınır; ikinci işlem beklemeden reddedilir.
3. Hedefin kimliği onaylı envanterle karşılaştırılır. Bir fark varsa işlem başlamaz.
4. Veritabanında başka oturum olmadığı doğrulanır.
5. Komut çalışır, kilit komut bitene kadar tutulur.

Bu sıra [sis_target_check.sh](tools/sis_target_check.sh) içinde. İki ayrı koşuda, S4-14 prova projelerinde denendi:

| Deneme | Sonuç |
| --- | --- |
| Doğru hedef | Komut çalıştı |
| Aynı JDBC adresi ve veritabanı adı, başka sunucu | Reddedildi |
| Yanlış veritabanı adı | Reddedildi |
| Eksik migration geçmişi | Reddedildi |
| Kilit başkasındayken ikinci işlem | Reddedildi |
| Veritabanına bağlı başka oturum | Reddedildi |
| Backend çalışırken | Reddedildi |

**Sınırları:**

- Uygulamanın dışında çalışan operasyonel bir korumadır. A2'nin yerine geçmez ve A2 testi sayılmaz.
- Kilidi yalnızca bu betiği kullananlar görür. Elle `docker compose up` yazan birini durdurmaz.
- Kontrol ile komut arasında kısa bir boşluk vardır. Bunu ancak A3'teki aynı bağlantı ve transaction içindeki kontrol kapatır.
- `prod` ve `demo` profillerinin birlikte açılması bu betikle denenmedi; A2 kapsamında kalıyor.

## 6. A2 için kod bulguları

22 Aralık'taki bulgular. Bugünkü karşılıkları: (1) #101'de `demo-admin` komutu Spring açılmadan kapanır. (2) Arda superuser hesabı kabul etmedi; #101 ayrı coordinator, runtime ve migration rolleri kullanır. (3) Aynı anahtar #103'te Flyway için de kullanılır. (4) Hâlâ denenmedi.

1. **Preflight, Spring başlamadan önce çalışmalı.** `OperatorCli` `postgres` profiliyle context açıyor ve bu profilde `spring.flyway.enabled=true`. Eski şemalı bir hedefte, operator komutu daha hiçbir kontrol yapılmadan bekleyen migration'ları uygular. "Pending migration reddedilir" kuralı context açıldıktan sonraki bir kontrolle sağlanamaz.
2. **Uygulama kullanıcısı Compose kurulumunda superuser.** `POSTGRES_USER` ile oluşturulan rol bu yetkiyi alıyor. Demo için engel değil; yanlış hedefte zararı büyütür. Ayrı bir karar konusu.
3. **Var olan kilit:** `InitialAdminBootstrap`, `pg_advisory_xact_lock(0x534953, 1)` kullanıyor. A3'te yeni kilit seçilirse bununla sırası belirlenmeli.
4. **Etkileşimsiz çalışma yok:** `OperatorCli` gerçek bir konsol istiyor. Container içinde TTY ile çalışması henüz denenmedi.

## 7. E3 ve E5 kaydı için hazırlık

Kaynaklar henüz **oluşturulmadı**. Sıra:

1. #94, #101 ve #103'ün son SHA'sı kabul edilir; Mert kaynakların oluşturulmasına izin verir.
2. Bölüm 4'teki sınırlarla yeni proje açılır, V1–V7 ve DDL koruması kurulur, backend durdurulur.
3. Aşağıdaki değerler okunur ve Arda'ya sunulur. Komut kendi beklenen değerini kendisi yazamaz.
4. Onaylanan değerler #101'deki kimlik doğrulamasına ve `sis_target_check.sh` betiğine sabitlenir.

#101'deki `s404_resource_witness.py` 12 alan ister:

| Alan | Kaynak | `sis_target_check.sh describe` gösteriyor mu? |
| --- | --- | --- |
| `jdbcTarget`, `project`, `volumeName`, `imageId` | Compose ve Docker | Evet |
| `database`, `systemIdentifier`, `serverVersion`, `recovery` | PostgreSQL | Evet |
| `containerId`, `networkId`, `volumeCreatedAt`, `imageDigest` | `docker inspect` | Hayır, ayrıca okunmalı |

Volume'un oluşturulma zamanı önemlidir: kopyalanan bir volume'da `system_identifier` aynı kalır, oluşturulma zamanı değişir.

**Geri yüklenen veritabanı hedef olamaz.** 15 `CHECK` metni değiştiği için #101'in fingerprint kontrolü onu reddeder. Ayrıntı [backup/restore planında](S4-14_Backup_Restore_Plan.md) ve ayrı V7 PR'ındadır.

## 8. E3 ve E5: ihtiyaç, maliyet ve güvenlik

**Durum, 25 Aralık 2026:** Rapor. Hiçbir kaynak oluşturulmadı veya satın alınmadı.

### İhtiyaç

| Kaynak | Gereken | Dayanak |
| --- | --- | --- |
| PostgreSQL | 18.7, sabit imaj; tek volume, tek ağ, kapalı port, `healthy` durumu | `s404_resource_witness.py` |
| Bellek | Boştayken 455 MB (backend 362, PostgreSQL 82, nginx 11). Rahat çalışma için 4 GB önerilir | İzole prova, 25 Aralık |
| Disk | Yaklaşık 20 GB. Denenen en büyük veri 477 MB, yedeği 35 MB | [Backup/restore planı](S4-14_Backup_Restore_Plan.md), #106'daki sürüm, bölüm 10 |
| Erişim | Docker'ı yöneten bir kişi; denetim container, volume ve ağ bilgisini okuyor | Aynı betik |

Bu koşullar yüzünden **yönetilen PostgreSQL servisi uygun değil**: kendi container ve volume'umuz olmadan E5 denetimi geçmez.

### Seçenekler

| Seçenek | Maliyet | Artı | Eksi |
| --- | --- | --- | --- |
| **A. Barış'ın makinesinde yeni, izole Compose projesi (önerim)** | 0 | Hazır; bugünkü prova da böyle yapıldı | Makine açık kalmalı. WSL boşta kapanıyor. Dışarıdan erişim yok |
| B. Kiralık sunucu, 4 GB | [Hetzner](https://www.hetzner.com/cloud/): yaklaşık 5–10 €/ay, KDV ve IPv4 hariç. [DigitalOcean](https://www.digitalocean.com/pricing/droplets): yaklaşık 24 $/ay | Sürekli açık, zamanlayıcı kurulabilir | HTTPS, güvenlik duvarı, güncelleme ve ödeme sorumlusu gerekir |
| C. Öğrenci kredisiyle Azure sanal makinesi | [100 $ kredi, 12 ay, kart gerekmez](https://azure.microsoft.com/en-us/pricing/offers/ms-azr-0170p) | Ücretsiz başlangıç | B'deki işler aynen gerekir; kredi bitince abonelik kapanır |

Fiyatlar 25 Aralık 2026 web aramasından; satın almadan önce sağlayıcının sayfasından doğrulanmalı.

**Neden A?** S4-04 yalnızca izole bir demo/test hedefi istiyor; sürekli açık bir sunucu gerekmiyor. B ve C, dışarıdan sürekli erişim gerekirse ayrı bir kararla açılmalı.

### Güvenlik

| Konu | A | B ve C'de ek olarak |
| --- | --- | --- |
| Ağ | PostgreSQL kapalı, HTTP yalnızca `127.0.0.1` | HTTPS zorunlu; yalnızca 443 ve kısıtlı SSH açık |
| Veritabanı hesapları | Uygulama ve migration için iki ayrı hesap, ikisi de superuser değil | Aynı |
| Parola ve JWT anahtarı | Depo dışında, 600 izinli dosya | Sunucuya elle aktarılır, CI'a verilmez |
| Yedek | Kişisel veri ve parola hash'i içerir; 700/600 izin | İkinci kopya şifreli ve başka yerde |
| Veri | Yalnızca sentetik | Yalnızca sentetik |

### Kaynak oluşturulmadan önce gereken değişiklikler

#78'in Compose dosyası olduğu gibi kullanılırsa hedef denetimi geçmez: PostgreSQL portu açık, varsayılan kullanıcı adı farklı ve uygulama hesabı superuser. Denenen çözümler [deployment belgesinin](S4_Deployment_Readiness.md) 2. bölümünde (U2–U4).

### Gereken onaylar

1. **Mert:** A seçeneğiyle kaynakların oluşturulması.
2. **Arda:** U2–U4 çözümleri ve uygulama hesabının yetki listesi.
3. Oluşturulunca 12 değer okunur ve Arda'ya sunulur (bölüm 7). E3 ve E5 ancak o zaman kapanır.

## 9. İzole Compose planı

**Durum, 25 Aralık 2026:** Mert planı uygun buldu (mesaj; GitHub kaydı [TODO]). **Oluşturma izni verilmedi;** önce Arda'nın superuser olmayan iki hesap için kararı (U4) bekleniyor. Hiçbir kaynak oluşturulmadı. Plan yalnızca `docker compose config` ile doğrulandı; bu komut dosyayı okur, kaynak açmaz.

`<sha7>`, onaylanan nihai SHA'nın ilk 7 hanesidir.

| Konu | Plan |
| --- | --- |
| Proje | `sis-s4-04-<sha7>` |
| Container | `postgres`, `backend`, `frontend`; her biri 1 adet |
| İmajlar | PostgreSQL 18.7, sabit digest. `sis-s4-04-backend:<sha7>` ve `sis-s4-04-frontend:<sha7>`, onaylı SHA'dan derlenir; image ID kaydedilir |
| Volume | Yalnızca `sis-s4-04-<sha7>_candidate_postgres`, `/var/lib/postgresql`. Yeni ve boş; var olan bir volume bağlanmaz |
| Ağ | Yalnızca `sis-s4-04-<sha7>_s404`, bridge. Alt ağı Docker seçer; üç container da yalnızca bu ağdadır |
| Portlar | PostgreSQL ve backend dışarı **kapalı**. Yalnızca `127.0.0.1:18084` → frontend 8080 |
| Bellek ve disk | Boştayken yaklaşık 455 MB; disk için bölüm 8. Sınır tanımlanmadı |
| Gizli değerler | WSL'de depo dışında, klasör 700, dosya 600. Rastgele üretilir, rapora yazılmaz |
| Veri | Yalnızca sentetik |

**Port neden 18084?** 18080, durdurulmuş dört eski prova projesinde tanımlı; biri açılırsa çakışır. 5432'yi Windows'taki PostgreSQL kullanıyor.

**Çakışma kontrolü, 25 Aralık:** `sis-s4-04-` ile başlayan container, volume veya ağ yok. 18084 ne WSL'de ne Windows'ta dinleniyor. Kontrol, oluşturmadan hemen önce tekrarlanır.

#78/#83'ün `compose.yaml` dosyasına eklenecek ek dosya:

```yaml
name: ${SIS_S404_PROJECT:?Set sis-s4-04-<first 7 characters of the approved SHA>}
services:
  postgres:
    ports: !reset []
    networks: [s404]
  backend:
    image: ${SIS_S404_BACKEND_IMAGE:?Set the image built from the approved SHA}
    networks: [s404]
  frontend:
    image: ${SIS_S404_FRONTEND_IMAGE:?Set the image built from the approved SHA}
    networks: [s404]
networks:
  s404:
```

Özel env dosyasında ayrıca `POSTGRES_USER=postgres` (U3), `SIS_HTTP_PORT=18084`, veritabanı parolası ve JWT anahtarı bulunur. Proje adı veya imaj verilmezse Compose durur.

**İzin gelince sıra:**

1. Çakışma kontrolü tekrarlanır; var olan container, volume ve ağların listesi kaydedilir.
2. İmajlar onaylı SHA'dan derlenir. U1 düzeltmesi o kaynakta olmalıdır.
3. Önce yalnızca PostgreSQL açılır. Hesaplar ve şema, Arda'nın onayladığı U4 yetki listesiyle kurulur.
4. 12 değer okunur ve Arda'ya sunulur (bölüm 7). Provisioning CLI kapalı kalır.
5. Eski kaynak listesi yeniden karşılaştırılır; değişmemiş olmalıdır.

**Geri alma:** Proje yalnızca `stop` ile durdurulur; volume kalır. Silme ayrı onay ister.

**Açık noktalar:**

- Compose dosyası uygulama ve Flyway için hâlâ aynı superuser hesabını kullanıyor. İki ayrı hesap (U4) Arda'nın kararından sonra eklenir; o zamana kadar bu plan E4 şartını **karşılamaz**.
- WSL boşta kalınca Docker da durur. Değerler okunurken WSL açık tutulmalıdır.
