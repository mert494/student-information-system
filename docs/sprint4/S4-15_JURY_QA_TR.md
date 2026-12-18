# S4-15-A — Türkçe teknik jüri soru-cevap rehberi

Yerel savunma taslağı; [mimari ekteki sürüm ayrımı](S4-15_ARCHITECTURE_DEFENSE.md#1-sürüm-ve-kapsam-sınırı)
geçerlidir. Yanıtlar kabul edilmiş `f50d76f…` kaynak davranışını anlatır; PR #78/79
ve sentetik harness yalnız açıkça işaretli sorularda aday kanıtıdır.

## Güvenlik ve sistem sınırı

**1. Neden microservice değil?** Tek Java backend process'i vardır. HTTP,
application/domain ve persistence ayrımı process içindedir; frontend ayrı web
uygulaması, PostgreSQL ayrı data store'dur. Ayrı servis deployment'ı/mesaj kuyruğu
uygulanmış değildir. Kaynak: [uygulama entry][BOOT], [mimari/C4 eşleme][DEF].

**2. Frontend DB'ye doğrudan bağlanıyor mu?** Hayır. `SisApi` relative HTTP API
çağrıları yapar; DB URL/parolası backend datasource ayarıdır. Vite development
proxy ile unmerged Nginx adayı aynı kaynak değildir. Kaynak: [SisApi][API], [PG].

**3. JWT kullanırken neden Session tablosu var?** İmza kimlik ve bütünlüğü sağlar;
sunucu `sid` ile aktif, süresi dolmamış, iptal edilmemiş session/account eşleşmesini
kontrol eder. HTTP transport stateless; authorization state DB-backed'dir.
Kaynak: [AccessTokens][JWT], [AccountSessionStore][STORE].

**4. Token ne kadar yaşar, rol token'da mı?** HS256; `sub`, `sid`, `iat`, `exp`;
tam 15 dakika, refresh yok. Canlı rol DB'den çözülür. UI login response'undaki rolü
menü için kullanır; backend bunu yetki kaynağı kabul etmez. Kaynak: [JWT], [AUTHZ].

**5. Token nerede saklanıyor?** `MvpApp` state/ref ve API instance belleğinde.
localStorage/sessionStorage/cookie persistence yok; reload yeniden login ister.
Bu XSS'e karşı mutlak koruma değildir; token çalışma anında JavaScript erişimindedir.
Kaynak: [MvpApp][UI], [SisApi][API].

**6. Logout gerçekten ne yapar?** POST `/api/v1/auth/logout` server session'ın
revoked_at alanını günceller, başarı 204'tür. Sonraki protected kullanım reddedilir.
UI ağ hatasında bile yerel oturumu siler, fakat server revocation doğrulanmadığını
söyler. Devam eden işlemlerin DB kilit sırası ayrıca önemlidir; tüm geçmiş
isteklerin geri alındığı iddia edilmez. Kaynak: [login/logout service][LOGIN], [STORE], [UI].

**7. Parola ve signing key nasıl korunuyor?** Argon2id encoder kullanılır
(salt 16, hash 32 byte; p=1, memory 19456 KiB, iterations 2). Secret yalnız environment
kaynağından alınır; en az 32 decoded byte gerekir. Default credential/public signup
yoktur. Rate limiting, rotation ve production güvenlik kabulü tamamlandı denmez.
Kaynak: [PasswordHashing][HASH], [AuthenticationConfiguration][CFG].

**8. Menü gizlemek RBAC için yeterli mi?** Hayır. Security filter default deny-all
ve authentication uygular; service authorization canlı rol/ownership kontrol eder.
Token'a/client JSON'una rol eklemek ADMIN yapmaz. Student read ownership, yönetim
işlemleri ve on-behalf enrollment ayrı guard'lardır. Kaynak: [SEC], [AUTHZ], [CRUD].

**9. Auth kapalıysa uygulama herkese açılır mı?** Hayır. Business route'lar deny-all;
GET `/health` public kalır. Geçersiz bearer gönderilirse public istek de reddedilebilir.
CSRF, cookie auth kullanılmadığı için devre dışı; bunun TLS/XSS çözümü olduğu
söylenmez. Kaynak: [AuthenticationSecurity][SEC].

## Transaction, concurrency ve veri modeli

**10. İki öğrenci son koltuğu aynı anda isterse?** Son kontrol offering FOR UPDATE
kilidi altında yapılır. İlk commit'ten sonra ikinci transaction güncel occupancy'yi
okur ve doluysa insert yapmaz. Domain policy tek başına bu garantiyi sağlamaz.
Kaynak: [atomic adapter][ATOMIC], [reader][READER], [transaction configuration][TX].

**11. Discovery'de görünüyor; kayıt niye 409 olabilir?** Liste bir snapshot'tır,
rezervasyon değildir. Kontenjan, durum veya zaman aralığı iki istek arasında
değişebilir. Son işlem güncel server clock ve DB facts ile yeniden karar verir.
ADMIN için de aynı business kuralları geçerlidir. Kaynak: [LOOKUP], [ATOMIC], [POLICY].

**12. REQUIRES_NEW / READ_COMMITTED neden kullanılıyor?** Authoritative write kendi
transaction'ında commit eder; caller eski bir outer snapshot'a güvenmez. Kilit
bekledikten sonraki sorgular yeni commit edilmiş veriyi görür. Başarı receipt'i
transaction execute dönüşünden, yani commit sonrasından gelir. Kaynak: [TX], [ATOMIC].

**13. Duplicate veya kapasite yalnız Java ile mi korunuyor?** Duplicate pair için
DB unique constraint vardır. Kapasite için `capacity>0` CHECK yanında occupancy
sayımı ve ortak kilit protokolü gerekir; DB CHECK aggregate count sınırını kendisi
kurmaz. Internal capacity change aynı offering kilidini kullanır. Kaynak: [V4], [CAPACITY].

**14. Tarih sınırları ve timezone nedir?** Start dahil, end hariç; karar server UTC
Instant ile verilir, PostgreSQL TIMESTAMPTZ kullanılır. Türkçe gösterim veya jüri
saati İstanbul olabilir; browser saati yetki/uygunluk kaynağı değildir. Eski demo
penceresi artık geçerli olmayabilir. Kaynak: [POLICY], [V4], [PG].

**15. Flyway ile Hibernate neyi ayrı yapıyor?** Flyway V1–V6 schema değişikliklerini
uygular/doğrular; Hibernate `ddl-auto=validate` ile mapping kontrol eder. Uygulanmış
migration değiştirilmez. V6 populated Account'larda açık role mapping yoksa fail
eder; otomatik privilege default'u yoktur. Kaynak: [PG], [V6].

**16. Neden kredi alanları NUMERIC/BigDecimal?** Pozitif finite decimal değerler
korunur; mevcut kararda sabit akademik scale veya maximum yoktur. Frontend approved
credit token'larını precision kaybı olmadan taşır. Bu, önerilen Grade ölçeği için
karar değildir. Kaynak: [V3], [SisApi][API].

## Docker, CI/CD ve test kanıtı

**17. Sistem şu an tek Compose komutuyla kanıtlandı mı?** PR #78 bunun build/config
adayıdır, merge edilmemiştir. Nginx → backend → PG; Barış exact HEAD için build/startup/readiness/proxy/anonymous-denial/restart/recreation/recovery PASS raporladı. Gerçek login, RBAC, logout ve iş verisi readback NOT RUN; Arda final review PENDING. Kaynak: [PR #78 runbook][RUNBOOK78].

**18. Health yeşilse DB ve tüm iş akışları sağlıklı mı?** Hayır. Backend `/health`
DB sorgulamaz. Compose'da PG authenticated SQL health başlangıç sırasını destekler;
Nginx health kendi process'ini ölçer. Sonraki DB kesintisi/recovery ayrıca test
edilmelidir. Kaynak: [HealthController][HEALTH], [PR #78 Compose][COMPOSE].

**19. Volume backup mıdır?** Hayır. Volume restart persistence için araçtır.
Dump/restore, retention, erişim kontrolü, key/session politikası ve ölçülmüş
RPO/RTO ayrı işlerdir. Bu hazırlıkta hiçbir restore veya DB reset yapılmadı.
Kaynak: [PR #78 Compose][COMPOSE], [demo önkoşulları][DEMO].

**20. 126 test neyi kanıtlıyor?** PR #78 HEAD `e692c…` için run 49855260166 attempt2'deki
sekiz PostgreSQL profile ait 126 exact testin offline artifact bütünlüğünü; online provenance kabulünü değil.
Altı eski başarılı execution devralındı; iki profil yeni çalıştı. Unit/contract
tekrarları eklenmez. Reporter PR #79 güncel HEAD `fc3be4a…` ile ayrı kaynaktır; F79-1 RESOLVED, F79-4/F79-5 MAJOR OPEN; online FAIL, offline origin-unverified.
Kaynak: [reporter][REPORTER], [run](https://github.com/mert494/student-information-system/actions/runs/49855260166/attempts/2).

**21. PASS / FAIL / NOT RUN / MISSING EVIDENCE farkı?** PASS doğrulanmış kanıt;
FAIL runner failure veya tutarsız kanıt; NOT RUN explicit skipped execution;
MISSING EVIDENCE eksik dosya/provenance, testin hiç çalışmadığı sonucu değildir.
Offline hash origin imzası değildir. Kaynak: [reporter][REPORTER], [PR #79 belgesi][REPORTDOC].

**22. CI kırmızıysa uygulama bozuk mu?** Önce failure aşaması incelenir. Run 49861722195
HTTP job'ının artifact'i Failsafe 3.6.1 JAR resolution failure gösterir, HTTP 429
göstermez. Cache restore başarılı olsa da içerik kanıtı yok; transient nedeni
kesinleşmediği için retry yapılmadı. Run49862308588 Student/Course retained build.log'ları Failsafe dependency resolution/HTTP429 gösterir. Yeni HEAD run50092772013 SUCCESS; bu cache düzeltmesi veya bütün eski arızaların giderildiği iddiası değildir. Kaynak: [handoff][DEMO], [CI workflow][CI].

**23. Playwright sonucu gerçek SIS E2E mi?** Hayır. Yerel provisional harness yalnız
synthetic HTML etkileşimidir. Pozitif exit 0, kasıtlı assertion exit 1 ve retry 0 ile
runner/report davranışı gösterildi. Ürün fixture, live stack, 14 senaryo ve Arda'nın
formal tooling kabulü ayrı bekliyor. Kayıt: [mimari ekteki provisional özet][DEF].
[Harness Draft PR #81](https://github.com/mert494/student-information-system/pull/81) yayımlanmıştır; formal tooling kabulü bekler.

**24. Instructor/Grade/cancellation niye gösterilmiyor?** INSTRUCTOR enum/binding/
internal guard mevcut, fakat desteklenen ürün provisioning ve assigned listing
akışı yok. Grade/publication/audited corrections ve cancellation uygulanmış
değil. Gelecek kapsam önerisini mevcut ürün davranışı gibi anlatmıyoruz.
Kaynak: [scope reconciliation][CONTRACT], [operator CLI][OPERATOR], [V4].

**25. Başlıca trade-off ve kalan borç nedir?** DB-backed session ek DB erişimi;
pessimistic locking hot offering'de bekleme; discovery findAll/filter ölçekleme;
UI error/focus/reflow MINOR'ları; CI dependency reliability; eksik recovery ve
SonarQube/debt raporu. Ölçülmüş debt yüzdesi/performance SLA veya yeni final
waiver iddia edilmiyor. Kaynak: [LOOKUP], [QA], [mimari riskler][DEF].

[DEF]: S4-15_ARCHITECTURE_DEFENSE.md
[DEMO]: S4-15_DEMO_AND_HANDOFF.md
[BOOT]: ../../backend/src/main/java/com/example/sis/SisFoundationApplication.java
[API]: ../../frontend/src/api/sis.ts
[UI]: ../../frontend/src/MvpApp.tsx
[PG]: ../../backend/src/main/resources/application-postgres.properties
[JWT]: ../../backend/src/main/java/com/example/sis/auth/AccessTokens.java
[STORE]: ../../backend/src/main/java/com/example/sis/auth/AccountSessionStore.java
[AUTHZ]: ../../backend/src/main/java/com/example/sis/auth/AccountAuthorizationService.java
[LOGIN]: ../../backend/src/main/java/com/example/sis/auth/AccountAuthenticationService.java
[HASH]: ../../backend/src/main/java/com/example/sis/auth/PasswordHashing.java
[CFG]: ../../backend/src/main/java/com/example/sis/auth/AuthenticationConfiguration.java
[SEC]: ../../backend/src/main/java/com/example/sis/auth/AuthenticationSecurity.java
[CRUD]: ../../backend/src/main/java/com/example/sis/api/http/StudentCourseHttpService.java
[ATOMIC]: ../../backend/src/main/java/com/example/sis/enrollment/persistence/PostgresAtomicEnrollmentAdapter.java
[READER]: ../../backend/src/main/java/com/example/sis/enrollment/persistence/EnrollmentStateReader.java
[TX]: ../../backend/src/main/java/com/example/sis/enrollment/persistence/EnrollmentTransactions.java
[LOOKUP]: ../../backend/src/main/java/com/example/sis/api/http/RuntimeLookupService.java
[POLICY]: ../../backend/src/main/java/com/example/sis/enrollment/domain/CourseOfferingPolicy.java
[CAPACITY]: ../../backend/src/main/java/com/example/sis/enrollment/persistence/CourseOfferingPersistenceService.java
[V3]: ../../backend/src/main/resources/db/migration/V3__create_department_course.sql
[V4]: ../../backend/src/main/resources/db/migration/V4__create_offering_enrollment.sql
[V6]: ../../backend/src/main/resources/db/migration/V6__account_roles_instructor_link.sql
[HEALTH]: ../../backend/src/main/java/com/example/sis/health/HealthController.java
[CI]: ../../.github/workflows/ci.yml
[CONTRACT]: ../sprint3/Runtime_Contract_Reconciliation.md
[OPERATOR]: ../../backend/src/main/java/com/example/sis/operator/OperatorCli.java
[QA]: ../sprint3/Sprint3_QA_Acceptance_Report.md
[COMPOSE]: https://github.com/mert494/student-information-system/blob/05090daf264ee849e73dd2d6d3d8af85fe563673/compose.yaml
[RUNBOOK78]: https://github.com/mert494/student-information-system/blob/05090daf264ee849e73dd2d6d3d8af85fe563673/docs/sprint4/S4-03_RUNTIME.md
[REPORTER]: https://github.com/mert494/student-information-system/blob/fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a/scripts/report_integration_evidence.py
[REPORTDOC]: https://github.com/mert494/student-information-system/blob/fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a/docs/sprint4/S4-05_EVIDENCE_REPORTING.md

## 18 Aralık 2026 — bağımsız kanıt güncellemesi

[Ahmet'in QA re-review'ü](https://github.com/mert494/student-information-system/pull/79#pullrequestreview-6397319009), reporter HEAD
`fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a`: **F79-1 RESOLVED**;
**F79-4 MAJOR OPEN** (job-log redirect sırasında Authorization aktarımı),
**F79-5 MAJOR OPEN** (mutable PR head decoration kimlik kontrolü).
Karar COMMENT; APPROVE değildir. 85 script + 24 submission = **109/109**
Ahmet tarafından tekrar çalıştırıldı. [CI run 50092772013](https://github.com/mert494/student-information-system/actions/runs/50092772013)
bu HEAD için SUCCESS; CI yeşili açık bulguları kapatmaz.

Ahmet'in özgün sekiz artifact ile `--offline` sonucu PASS/126, exit 0 ve
`OFFLINE: origin unverified`; varsayılan online ve `--require-complete` online
exit 1. Offline bütünlük başarısı online provenance kabulü değildir.
F79-1'in on negatif regresyonu, ilk review'ün on negatifi ve dropped-test
forgery reddedildi. F79-3 hata ayrıntısı MINOR kısmen açık. Yeni kaynak düzeltmesi,
gerçek redirect testi, yeni HEAD CI ve Ahmet'in online/offline tekrar incelemesi
bekleniyor; offline-only kullanım kararı alınmış değildir.

[Barış'ın S4-03-B raporu](https://github.com/mert494/student-information-system/pull/78#issuecomment-7816744367), exact HEAD
`05090daf264ee849e73dd2d6d3d8af85fe563673`: config/eksik secret reddi,
image build, startup (19 s), authenticated SCRAM readiness, hardening, routing,
anonymous/invalid-bearer 401, security headers ve body-limit kontrolleri PASS.
Backend restart (6.2 s), yeni IP ile recreation (5.5 s), DB outage sonrası
recovery (1.1 s) ve aynı volume/system identifier/migration timestamp ile
stop/start ve tüm container recreation PASS olarak raporlandı. Bu oturumda
runtime yeniden çalıştırılmadı. Recovery ölçümü health ve **olmayan hesapla**
login denemesine dayanır; gerçek hesap login'i değildir.

Gerçek hesapla login, RBAC/roller, logout ve persisted iş verisi readback'i
**NOT RUN** (S4-04 bekleniyor). Browser E2E, container operator CLI ve crash/host
restart recovery de NOT RUN. Rapor sekiz PG profilini çalıştırmadı; onlar ayrı CI
kanıtıdır. Aynı boş volume'un korunması iş kaydı readback kanıtı değildir.
Duplicate security headers MINOR açık; DB outage sırasında health 200 liveness
sınırıdır; 401 charset gözlemi mevcut davranıştır. Barış'ın kararı COMMENT,
merge onayı değildir. **Arda'nın S4-03-B nihai değerlendirmesi PENDING**.

Tarihsel reporter snapshot: `2ba94256c1d4e53398c34c419e7839831e5ea738`,
[run 50089947195](https://github.com/mert494/student-information-system/actions/runs/50089947195) SUCCESS
ve 83+24=107 Python sonucu önceki HEAD kaydıdır; güncel HEAD/109 sonucu değildir.
