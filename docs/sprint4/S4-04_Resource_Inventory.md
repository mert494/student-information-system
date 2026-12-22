# Sprint 4: S4-04 için izole demo/test kaynak envanteri

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 22 Aralık 2026
**Durum:** Öneri, Arda'nın onayını bekliyor. Onaylanmış bir hedef henüz **yok**.
**İlgili Issue:** [TODO]

A2 preflight'ın karar metnini ve S4-04 kısmi implementasyonunu GitHub'da bulamadım. A2 tanımı için Mert'in `OPERATIONAL_QA.zip` paketindeki `MERGE_AND_IMPLEMENTATION.md` dosyasını kullandım. Kod incelemesi `develop` `2df1fa1` üzerinde yapıldı.

## 1. Arda'nın onaylaması istenen altı değer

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

Değerler `56fd54a` backend'inin kurduğu veritabanından okundu. Migration dosyaları `develop` `2df1fa1` ile aynı. Yeni bir migration eklenirse liste yeniden onaylanmalıdır.

## 4. İzolasyon sınırları

| Konu | Sınır |
| --- | --- |
| Proje | `sis-s4-04-<ilk 7 hane SHA>`. Bu adda bir kaynak varsa durulur |
| Volume ve ağ | Yalnızca projenin kendi volume'u ve ağı |
| Veri | Yalnızca sentetik demo/test verisi |
| PostgreSQL portu | Host'a açılmaz |
| HTTP | Gerekirse yalnızca `127.0.0.1:18080` |
| İmajlar | Onaylanan SHA'dan, immutable image ID ile |
| Parola ve JWT anahtarı | Depo dışında, 600 izinli özel dosyada; belgeye, mesaja ve kanıta yazılmaz |
| Yasak işlemler | `down -v`, `prune`, volume silme, Flyway `clean`/`repair`, var olan hesabın parolasını değiştirme |

**Hedef olarak kullanılmayacaklar:** S4-03-B, #83 ve S4-14 için açılan `sis-s4-03b-*`, `sis-s4-83-*` ve `sis-s4-14-*` projeleri ile makinedeki diğer bütün veritabanları.

## 5. Eşzamanlı deployment ve migration'ın dışlanması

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

1. **Preflight, Spring başlamadan önce çalışmalı.** `OperatorCli` `postgres` profiliyle context açıyor ve bu profilde `spring.flyway.enabled=true`. Eski şemalı bir hedefte, operator komutu daha hiçbir kontrol yapılmadan bekleyen migration'ları uygular. "Pending migration reddedilir" kuralı context açıldıktan sonraki bir kontrolle sağlanamaz.
2. **Uygulama kullanıcısı Compose kurulumunda superuser.** `POSTGRES_USER` ile oluşturulan rol bu yetkiyi alıyor. Demo için engel değil; yanlış hedefte zararı büyütür. Ayrı bir karar konusu.
3. **Var olan kilit:** `InitialAdminBootstrap`, `pg_advisory_xact_lock(0x534953, 1)` kullanıyor. A3'te yeni kilit seçilirse bununla sırası belirlenmeli.
4. **Etkileşimsiz çalışma yok:** `OperatorCli` gerçek bir konsol istiyor. Container içinde TTY ile çalışması henüz denenmedi.

## 7. Onaydan sonra yapılacaklar

1. Arda E1–E6'yı onaylar; Mert kaynakların oluşturulmasına izin verir.
2. Proje onaylı SHA'dan açılır, V1–V6 kurulur, backend durdurulur.
3. `sis_target_check.sh describe <proje>` çıktısı onaya sunulur. Çıktıda parola, anahtar veya kullanıcı adı yoktur.
4. Onaylanan çıktı, A2'nin allowlist'i ve betiğin beklenen dosyası olarak sabitlenir.
