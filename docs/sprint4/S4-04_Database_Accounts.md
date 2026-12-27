# S4-04: Uygulama ve migration hesaplarının ayrılması

**Hazırlayan:** Barış (`baryyss-001`), DevOps ve CI/CD
**Tarih:** 26 Aralık 2026
**Durum:** Aday. Arda'nın teknik incelemesi ve Ahmet'in bağımsız QA incelemesi bekleniyor.
**Taban:** PR #117, `84f42c63193f6f4087d193c2f5bd6235f7d7cdd8`
**Dayanak:** Arda'nın [hesap kararı](https://github.com/mert494/student-information-system/pull/101#issuecomment-8100309134) (26 Aralık)
**İlgili Issue:** [#65](https://github.com/mert494/student-information-system/issues/65)

Karar yalnızca hesap tasarımını onaylar. Bu değişiklik güvenilir manifesti, digest'i, #113 ve #106 pin'lerini değiştirmez; gerçek kaynak oluşturmaz, E3/E5 kaydı yapmaz ve CLI'ı açmaz.

## 1. Ne değişti?

| Arda'nın koşulu | Uygulama |
| --- | --- |
| Flyway varsayılanları kalksın | `application-postgres.properties`: `SPRING_FLYWAY_USER` ve `SPRING_FLYWAY_PASSWORD` zorunlu |
| Eksik veya aynı hesapta sistem açılmasın | `DatabaseAccounts`: bağlantı açılmadan önce dört değeri, iki adın farklı ve tam olarak `sis_app_runtime` ile `sis_s404_migrator` olduğunu denetler |
| Hesapların özellikleri ve üyelikleri tam olsun | `DatabaseAccounts`: migration'dan önce iki hesabı da PostgreSQL'e sorar ([Arda'nın #120 incelemesi](https://github.com/mert494/student-information-system/pull/120#issuecomment-8103633420)) |
| Veritabanının tamamına konan ayarlar ve sunucudaki başka veritabanları reddedilsin | `DatabaseAuthority` ([Arda'nın `bf51ed6` incelemesi](https://github.com/mert494/student-information-system/pull/120#issuecomment-8126073275) ve [test matrisi](https://github.com/mert494/student-information-system/pull/120#issuecomment-8127097831), [`cf3a0bb` kararı](https://github.com/mert494/student-information-system/pull/120#issuecomment-8128031302), bölüm 1.1) |
| Grup rolleri, dolaylı üyelikler ve etkin yetkiler de denetlensin | `DatabaseAuthority`: dört rolün ve `PUBLIC`'in bütün yetkilerini onaylanan listeyle karşılaştırır ([Arda'nın F120-2 kararı](https://github.com/mert494/student-information-system/pull/120#issuecomment-8124078965), bölüm 1.1) |
| `SET ROLE` gerçekten uygulansın | `MigrationLease`: migration'dan önce, aynı fiziksel bağlantıda PostgreSQL'e gerçek rolü sorar |
| İki hesabın sınırı testlerle gösterilsin | `DatabaseAccountsPersistenceCheck` (10 test) ve `DatabaseAccountsTest` |
| Uygulama hesabı kontrollü kaynağa eklensin | `DemoAdminV7Fixture`. Asıl manifest değişmedi (bölüm 4) |

Migration öncesinde şunlar da reddedilir:

- Ayardaki ad doğru, ama JDBC adresi veya havuz ayarı başka bir hesapla bağlanıyor.
- İki hesaptan biri superuser veya başka bir yönetici yetkisine sahip, `INHERIT` durumu yanlış ya da kendine özel rol ayarı veya bağlantı sınırı var.
- İki hesaptan birinin onaylanan tek üyeliği eksik, fazladan bir üyeliği var ya da `INHERIT`, `SET`, `ADMIN` seçenekleri farklı.

- `spring.flyway.enabled=false`. PostgreSQL içindeki denetimler migration ile birlikte çalıştığı için Flyway kapatılırsa atlanırdı.

Hata mesajları ayarın, rolün, nesnenin ve yetkinin adını yazar; ayar değerlerini ve parolaları yazmaz.

### 1.1 Etkin yetki denetimi (F120-2)

`DatabaseAuthority`, PostgreSQL kataloglarını tek sorguyla okur ve sonucu koddaki onaylı listeyle karşılaştırır. Listede olmayan veya çözülemeyen her satır ve eksik olan her zorunlu satır başlangıcı durdurur.

| Alan | Neye bakılıyor? |
| --- | --- |
| Rol özellikleri | İki hesap ve iki grup rolü: `LOGIN`, `INHERIT`, `SUPERUSER`, `CREATEDB`, `CREATEROLE`, `REPLICATION`, `BYPASSRLS`, bağlantı sınırı, role özel ayarlar |
| Rolsüz ayarlar | `ALTER DATABASE … SET` ve `ALTER ROLE ALL SET`: SIS veritabanında geçerli hiçbir kayıt olmamalı. Mesaj ayarın adını yazar, değerini yazmaz |
| Sunucudaki veritabanları | Sunucuda tam olarak dört veritabanı bulunur: hedef SIS veritabanı, `postgres`, `template0` ve `template1`. Beşinci bir veritabanı bağlantıya kapalı olsa da ret sebebidir; eksik veya adı değişmiş olan da. `template0` kapalı kalır. Diğer üçünde iki hesabın ve `PUBLIC`'in `CONNECT`, `CREATE` veya `TEMP` yetkisi olamaz. Tek istisna, PostgreSQL'in `template0` için `PUBLIC`'e verdiği `CONNECT`'tir; veritabanı kapalı olduğu için etkisizdir |
| Append-only audit ve satır erişimi | `grade_audit_append_only` trigger'ı açık, tanımı ve fonksiyonunun gövdesi V7'deki gibi olmalı. Başka trigger, kapatılmış foreign key trigger'ı, RLS veya policy olamaz. Event trigger olarak yalnızca #65'teki `sis_require_migration_lease` bulunabilir ve o da açık olmalı |
| Üyelikler | Bu dört rolün üye veya üst rol olduğu bütün satırlar, `INHERIT`, `SET` ve `ADMIN` ile birlikte. Zincirle ulaşılan roller ve `pg_read_all_data` gibi sistem rolleri de dahil |
| Yetkiler | Veritabanı, şema, tablo, sütun, sequence, fonksiyon, parametre, tablespace, foreign server ve large object. Dört rol ve `PUBLIC` için, `GRANT OPTION` ile birlikte |
| Etkin yetki | İki hesabın veritabanı, şema, tablo ve sequence üzerinde gerçekten yapabildikleri; cevabı PostgreSQL verir |
| Sahiplik | Uygulama tablolarının ve şemalarının sahibi yalnızca `sis_s404_schema_owner`; diğer üç rol hiçbir şeyin sahibi olamaz |
| Varsayılan yetkiler | `ALTER DEFAULT PRIVILEGES` kaydı olmamalı |
| PostgreSQL'in kendi nesneleri | `PUBLIC`'e kurulumdan sonra verilen yetkiler, örneğin `pg_read_file` veya `pg_authid` |

Denetim iki kez yapılır:

1. **Migration'dan önce:** lease alındıktan sonra, `SET ROLE` çalışmadan, migration oturumunda. V1–V7'nin yetkileri henüz olmayabilir; fazlası reddedilir.
2. **Migration'dan sonra:** uygulama hesabıyla, bağlantı havuzu açılmadan. Liste tam eşleşmelidir.

Bu katalogları her hesap okuyabildiği için ek yetki verilmedi.

## 2. Hesapların kurulması

Hesapları tek dosya kurar: [`scripts/sis_database_accounts.sql`](../../scripts/sis_database_accounts.sql). CI, Compose ve iki Playwright betiği aynı dosyayı kullanır.

- Parolaları ortam değişkeninden okur: `SIS_APP_RUNTIME_PASSWORD`, `SIS_MIGRATION_PASSWORD`. İkisi boş veya aynı olamaz.
- Yalnızca yeni ve boş bir veritabanında çalışır. İçinde nesne varsa hiçbir şeyi değiştirmeden durur.
- Roller önceden farklı yetkilerle kurulmuşsa veya başka bir rol bu dört rolden birine üyeyse işlemi geri alır.
- `postgres` ve `template1` üzerindeki `PUBLIC` yetkilerini de kaldırır. **Bu yüzden mevcut veya paylaşılan bir sunucuda çalıştırılmaz.**

## 3. Bilinmesi gerekenler

- **Eski volume'lar bu sürümle açılmaz.** Compose dosyayı yalnızca yeni volume'da çalıştırır. Tek hesapla kurulmuş bir veritabanında uygulama giriş yapamaz ve durur; veriye dokunmaz. Dönüştürme ayrı bir iştir ve yapılmadı.
- **Komut satırı aracı (operatör) da** iki hesabı ister, çünkü aynı profili kullanır.
- **Testler iki ayrı bağlantı kullanır.** Uygulama CI testlerinde `sis_app_runtime` ile açılır. Geçici sunucunun superuser hesabı yalnızca test verisini, test trigger'larını ve migration geçmişini okumak içindir.
- **Yeni bir migration yetki verir veya trigger, RLS ya da policy eklerse** `DatabaseAuthority` içindeki liste de aynı değişiklikte güncellenir. Güncellenmezse uygulama migration'dan sonra açılmaz.
- **Elle verilen her yetki yeniden başlatmayı durdurur.** Dört rol dışındaki rollere verilen yetkiler, örneğin `sis_s404_coordinator`, bu denetimin dışındadır; onları #101 manifesti denetler.
- **Denetim yalnızca başlangıçta çalışır.** Uygulama açıkken yapılan bir değişiklik bir sonraki başlatmada yakalanır.
- **Sunucuyu yalnızca SIS kullanır ve uygulama bunu denetler.** Hedef veritabanı, `spring.datasource.url` ile bağlanılan veritabanıdır. Yedekten dönüş veya deneme için aynı sunucuda ikinci bir veritabanı açılırsa, uygulama yeniden başlatılmadan önce kaldırılması gerekir; bağlantıya kapatmak yetmez. Geri yükleme denemesi için ayrı bir sunucu kullanmak daha güvenlidir.
- **Yönetilen PostgreSQL hizmetleri** kendi bakım veritabanını ekleyebilir. Böyle bir hedefte uygulama açılmaz; izinli liste ancak ayrı bir incelemeyle değişir.
- **Sunucu geneli ayarlar kapsam dışıdır:** `postgresql.conf` ve `ALTER SYSTEM SET` ile konan bir ayar iki hesaba da geçer ve bu denetimde görünmez.
- **Her hedef veritabanının kendi geçici cluster'ı vardır.** Birden fazla veritabanı kullanan CI profilleri `SIS_CI_POSTGRES_PORTS` ile verilen ayrı sunucuları kullanır. Her test için yeni veritabanı isteyen `migration-lease` profili ile `database-accounts` koruma testleri tek cluster'da sırayla çalışır; nedenleri [PostgreSQL CI](../sprint3/PostgreSQL_CI.md#clusters-and-database-ownership-120-f120-2) belgesindedir.
- **Testler yalnızca kendi oluşturduğu veritabanını kaldırır.** Önce sunucunun `system_identifier` değeri, sonra her veritabanındaki koşu işareti (koşu kimliği, cluster ve OID) denetlenir. Ad kanıt sayılmaz. Biri bile doğrulanamazsa test hiçbir şeyi kaldırmadan durur. Kaldırılanın Flyway geçmişi `target/database-history` altında kalır ve CI kanıtına eklenir.
- **Sunucu kimliği denetimi:** `s404_resource_witness.py` PostgreSQL'de tek mount kabul eder. Compose kurulum dosyasını ikinci bir mount olarak bağladığı için gerçek hedefte override dosyasına `configs: !reset []` ve `ports: !reset []` yazılır; hesaplar backend açılmadan önce `psql` ile elle kurulur. Bu yol geçici bir Compose projesinde denendi: tek mount, yayımlanan port yok, uygulama açıldı.
- #118'deki hosted workflow `84f42c6`'ya sabittir. Aday SHA değişirse workflow'daki SHA ve incelemesi de yenilenir.

## 4. Aday manifest

Asıl `security-metadata-v2.txt` ve `.sha256` **değişmedi**; digest hâlâ `239b176d…b8e5b`.

Kontrollü fixture artık kurulum dosyası gibi `postgres` ve `template1` üzerindeki `PUBLIC` yetkilerini de kaldırır. Bu değişiklik ne asıl manifesti ne de aşağıdaki adayı etkiler.

Kontrollü fixture, yalnızca derleme klasörüne bir aday yazar. Aday, boş ve geçici iki ayrı sunucuda aynı çıktı: `2bdc42717f71e611f64ea95f3c35fe344e8036f1cfb8294d043612993e55585c`. Asıl manifestten farkı tam üç satır, eksik satır yok:

~~~text
database-authority	["postgres", true, -1, false, "postgres", "sis_app_runtime", "CONNECT", false]
role	["sis_app_runtime", false, true, false, false, true, false, false, -1, null, null]
membership	["sis_grade_runtime", "sis_app_runtime", "postgres", false, true, true]
~~~

Bu değer onaylanmış bir digest değildir. Onay gelene kadar mevcut denetim, `sis_app_runtime` bulunan bir hedefi reddetmeye devam eder; bunun testi var.

Üretme komutu, `backend` içinde ve yalnızca yeni, geçici bir PostgreSQL 18.7 ile: `DemoAdminV7Fixture.main`. Argüman kabul etmez, gerçek hedefe bağlanmaz.

## 5. Test sonuçları

Bu bölüm ilk adayın sonuçlarıdır; kod commit'i `cef2fd6614285d9fed1353e6b16aa9155cec5838`. Tam ad, özellik ve üyelik denetimini Mert/Codex hazırladı ([yama](https://github.com/mert494/student-information-system/pull/120#issuecomment-8104410569)); o sürümün ve F120-2 denetiminin sonuçları [PR #120](https://github.com/mert494/student-information-system/pull/120)'dedir. Hepsi yerelde, WSL2 Ubuntu 24.04, JDK 21 ve geçici PostgreSQL 18.7 ile çalıştı. Veriler sentetiktir.

| Kontrol | Sonuç |
| --- | --- |
| Backend birim ve sözleşme testleri | 666 + 13, PASS |
| PostgreSQL profilleri (12 profil) | 200/200, PASS |
| Yerel güvenlik testleri (`s404_v7_review_inventory.json`) | 79/79, PASS |
| CI betiklerinin testleri | Python 131, Node 4, PASS |
| Playwright, not senaryoları | 6/6, PASS (`sis_app_runtime` ile) |
| Playwright, anonim senaryolar | 2/2, PASS |
| Compose, yeni volume | Backend `sis_app_runtime` ile açıldı, yeniden başladı; superuser parolası backend'de yok, loglarda parola yok |
| Compose, iki hesap aynı | Backend açılmadı |
| Compose, hesapsız veritabanı | Backend açılmadı, veritabanı boş kaldı |
| Kurulum dosyası: boş veya aynı parola, yanlış veritabanı, dolu veritabanı, farklı yetkili rol | Hepsi reddedildi |

**NOT RUN:** hosted CI, Windows, SonarQube, mevcut volume'ların dönüştürülmesi, #106 ile yedekten dönüş.

Yeni PostgreSQL testlerinin kapsamı:

| Test | Kanıtladığı |
| --- | --- |
| Uygulama iki hesapla çalışıyor | V1–V7, giriş, not girme, yayımlama ve öğrencinin okuması. Bütün nesnelerin sahibi `sis_s404_schema_owner` |
| Onaylanan yetkiler | Rol özellikleri, üyelik seçenekleri ve veritabanı yetkileri tam eşleşiyor |
| Uygulama hesabının sınırı | DDL, geçici tablo, migration geçmişi, not denetim kaydını değiştirme ve diğer rollere geçiş reddediliyor |
| Migration hesabının sınırı | `SET ROLE` olmadan hiçbir işlem yapamıyor; yalnızca şema sahibi rolüne geçebiliyor |
| Dolaylı yetkiyle başlangıç (F120-2) | `sis_grade_runtime` için `pg_read_all_data`, superuser yapılan `sis_s404_schema_owner`, zincirle gelen `pg_write_all_data` ve `PUBLIC` için `TEMP`: uygulama açılmıyor, veritabanı boş kalıyor. Hepsi geri alınınca V1–V7 çalışıyor |
| Migration'dan sonra değişen yetki (F120-2) | Fazla veya eksik yetkiyle yeniden başlatma reddediliyor. `sis_s404_coordinator` yetkileri ve lease koruması varken uygulama açılıyor |
| Rolsüz ayarlar ve ikinci veritabanı (F120-2) | `ALTER DATABASE … SET`, `ALTER ROLE ALL SET` ve başka bir veritabanı varken uygulama migration'dan önce de sonra da açılmıyor; önce denendiğinde veritabanı boş kalıyor. `RESET` ve `DROP` sonrasında açılıyor. Bağlantıya kapalı beşinci veritabanı da aynı şekilde ret |
| Eksik veya adı değişmiş veritabanı, fazladan `CONNECT` ve `TEMP` (F120-2) | `postgres`, `template0` ve `template1` adı değişince, `postgres` ve `template1` silinince ve herhangi birinde fazladan yetki varken gerçek başlatma migration'dan önce de sonra da reddediliyor. Test, reddin denetimin kendi mesajından geldiğini ve zincirde SQL hatası olmadığını ayrıca kontrol ediyor |
| Test temizliği ve sahiplik (F120-2) | Beklenen adı taşıyan ama bu koşunun oluşturmadığı veritabanı silinmiyor; içindeki veri ve koşunun kendi veritabanı yerinde kalıyor. Başka koşunun, başka cluster'ın veya kopyalanmış bir işaret de kabul edilmiyor |
| Append-only audit, trigger, RLS (F120-2) | Trigger kapatılınca, silinince veya fonksiyonu değiştirilince; başka trigger, event trigger, RLS veya policy eklenince ret. Kapatılan kilit event trigger'ı da ret |
| Onaylı listenin dışındaki yetkiler (F120-2) | 108'den fazla değişikliğin her biri iki hesabın oturumunda da reddediliyor; migration tarafında `SET ROLE` çalışmadan |
| Yanlış kurulum | Dokuz yanlış ayarın hepsi reddediliyor, veritabanı boş kalıyor. Doğru ayar aynı veritabanında çalışıyor |

## 6. Sıradaki adımlar

1. Arda'nın kaynak ve test incelemesi, Ahmet'in bağımsız QA incelemesi.
2. Onaydan sonra #101 manifesti, #113 digest'i ve #106 pin'leri birlikte güncellenir.
3. Kaynak değiştiği için final adayın SonarQube analizi ve Docker kontrolleri yeni SHA'da tekrarlanır.
