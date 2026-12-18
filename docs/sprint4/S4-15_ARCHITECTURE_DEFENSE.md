# S4-15-A — Mimari savunma eki

İlgili çalışma: [#34 — mimari](https://github.com/mert494/student-information-system/issues/34),
[#65 — runtime](https://github.com/mert494/student-information-system/issues/65),
[#64 — doğrulama](https://github.com/mert494/student-information-system/issues/64).
17 Aralık 2026 durum okuması; bağımsız inceleme adayıdır, Arda'nın yeni onayı değildir.

## 1. Sürüm ve kapsam sınırı

| Durum | Kaynak | Savunmada kullanılacak ifade |
| --- | --- | --- |
| Kabul edilmiş Sprint 3 | `f50d76f5a98f377ad9b59b017d9c3d3f20a5ca69`; tree `1fabfd888e3f28de782e101c74eb101f8c650b7d` | ADMIN/STUDENT MVP; aşağıdaki yerel kaynak bağlantıları bu snapshot'a aittir. |
| Unmerged Sprint 4 | [PR #78](https://github.com/mert494/student-information-system/pull/78), `05090daf264ee849e73dd2d6d3d8af85fe563673` | Full-stack Compose build/config adayı; Barış runtime kontrollerini raporladı; gerçek login/RBAC/iş verisi readback NOT RUN, Arda final review PENDING. |
| Unmerged Sprint 4 | [PR #79](https://github.com/mert494/student-information-system/pull/79), `fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a` | Offline integration evidence reporter; F79-1 RESOLVED; F79-4/F79-5 MAJOR OPEN; Arda kabulü bekliyor. Yeni HEAD CI başarılı; final kabul değildir. |
| Yayımlanmış provisional, unmerged | [Draft PR #81](https://github.com/mert494/student-information-system/pull/81), `4c996468c5be4cb6f2d9eb6bdbd5b0c49d8cb09a`, yedi dosya | Playwright 1.66.0 sentetik feasibility; Arda formal tooling kabulü ve ürün E2E kabulü yok. |
| Önerilen, ürün olarak uygulanmamış | Instructor provisioning/assigned offerings, Grade draft/publication/correction/Student read, cancellation | PO ürün kuralları bu oturumdaki kullanıcı talebiyle bağlayıcıdır; kesin Arda API/DB/transaction sözleşmesi ve kapasite kararı bekliyor; geçmişteki sınırlı role/binding altyapısı yeni ürün akışı değildir. |

Bu ek geçmiş kararları yeniden yazmaz. SRS/mimari belgelerindeki Draft/Proposed
etiketleri ve SHA'ya bağlı review kayıtları korunur; bütün eski çizimlerin bütün
ayrıntılarını güncel, onaylı runtime davranışı olarak sunmayız.

## 2. Türkçe kısa anlatım

“Sistemimiz tarayıcıdaki React arayüzü, tek Spring Boot backend uygulaması ve
PostgreSQL veri katmanından oluşuyor. Backend içindeki HTTP, authorization,
application/domain ve persistence sorumlulukları ayrı; bunlar ayrı microservice
değil. Arayüz yalnız API'ye erişir; DB kimlik bilgileri veya SQL tarayıcıya gitmez.

JWT'nin imzası ve 15 dakikalık süresi kontrol edilir. Ayrıca her protected istekte
sunucudaki Account ve Session durumu okunur. Rol ve öğrenci sahipliği client'tan
alınmaz. Logout session'ı iptal eder; arayüz menüsünün gizlenmesi güvenlik sınırı
olarak kullanılmaz.

Ders kaydında discovery yalnız anlık uygunluk bilgisidir. Son karar, offering
satırı kilitlenmişken güncel durum ve doluluk yeniden okunarak verilir. Insert
ve commit tamamlanmadan başarı dönülmez. Unique pair constraint aynı öğrencinin
aynı offering'e iki kez yazılmasını ayrıca engeller.

Sprint 4'te tek komutluk Compose adayı ve integration evidence reporter ayrı
Draft PR'lardadır. 126 gerçek PostgreSQL testi offline bütünlük kontrolüyle
doğrulandı; bu browser E2E, SonarQube, recovery veya final teslim kabulü değildir.”

## 3. Mevcut çizimleri yeniden kullanma ve kaynak eşlemesi

Arda'nın [mimari belgesi][ARCH] ve çizimleri yerinde bırakıldı. Container çiziminin
son değişikliği `0f8d985ef38b2b3dc3f73282554643c7db65ce74`, author `ardaberkkara1`;
mimari belgesinin son değişikliği `86a296887d7a6bc7cb8e3333c91395216478ca99`,
author `ardaberk00`. Katkı geçmişi korunur; bu ek çizimleri kendine mal etmez.

![Arda'nın mevcut C4 container çizimi; tarihsel öneri etiketleri korunmuştur](../diagrams/Sprint2_Container.svg)

| Mevcut eser | Gerçek kaynak eşlemesi ve sunum düzeltmesi |
| --- | --- |
| [C4 context](../diagrams/Sprint2_System_Context.svg) | Dört önerilen aktörün tamamı eşit ürün kapsamı değildir. Runtime rolleri ADMIN/STUDENT/INSTRUCTOR; kabul edilmiş ürün akışları ADMIN/STUDENT ağırlıklıdır. Ayrı Student Affairs rolü yoktur. |
| [C4 container](../diagrams/Sprint2_Container.svg) | Web → API → DB sınırları korunur. React/TypeScript [entry][ENTRY], [API adapter][API], Java 21/Boot [POM], [PG configuration][PG] somut eşlemelerdir. “Framework/deployment Pending” etiketi tarihsel tasarım durumudur. |
| [C4 component](../diagrams/Sprint2_Component.svg) | Auth: [SEC]/[AUTHZ]; öğrenci/ders HTTP: [CRUD]; enrollment: [ENROLL]/[ATOMIC]; DB: JDBC/JPA. Çizimdeki Grade Management ve soyut dispatch ayrı çalışan ürün servisleri değildir. |
| [Session sequence](../diagrams/Sprint2_Sequence_Session_Lifecycle.svg) | `sid`/revocation fikri uygulanmış. Eski DELETE `/sessions/current` yerine POST `/api/v1/auth/logout`; login POST `/api/v1/auth/login`; gerçek süre 900 saniye, refresh yok. |
| [Enrollment sequence](../diagrams/Sprint2_Sequence_Enrollment.svg) | `/registrations` yerine `/api/v1/enrollments`; ADMIN için ayrıca `/api/v1/students/{studentId}/enrollments`. Prerequisite conflict çizimde öneridir, runtime'da prerequisite doğrulaması yoktur. |
| [Domain class](../diagrams/Sprint2_Domain_Class.svg) | Mantıksal Registration fiziksel `enrollment` ile eşlenir. Grade ilişkisi tasarım kararıdır; Grade tablosu/API'si yoktur. Offering'in tek zorunlu instructor FK'sı vardır; Section yoktur. |
| [Grade entry](../diagrams/Sprint2_Sequence_Grade_Entry.svg), [published grades](../diagrams/Sprint2_Sequence_Published_Grades.svg) | Yalnız gelecek kapsam açıklamasında gösterilir; uygulanmış ekran/endpoint gibi demo edilmez. |

## 4. İletişim, authentication ve authorization

| Sınır | Uygulanmış davranış | Kaynak |
| --- | --- | --- |
| Browser → frontend | React `MvpApp`; token yalnız sekme belleğinde, reload yeniden login ister. | [ENTRY], [UI] |
| Frontend → backend | Same-origin relative `/api/v1`; Authorization Bearer; `credentials: omit`, no-store, redirect error. Development Vite proxy API'yi loopback backend'e taşır. Static Vite preview tek başına proxy değildir. | [API], [VITE] |
| Backend → PostgreSQL | `postgres` profili; Spring datasource, JDBC/JPA; Flyway migration, Hibernate validate. Default profil DB auto-configuration'ı kapatır. | [PG], [DEFAULT] |
| Auth transport | Cookie/form/basic auth yok; HTTP session oluşturulmaz. Bu nedenle CSRF devre dışıdır. Bu seçim XSS/TLS sorunlarını çözmez. Auth disabled durumda business route'lar deny-all; `/health` process endpoint'idir. | [SEC] |
| JWT/session | HS256 allowlist; en az 32 decoded byte secret env'den; sub/sid/iat/exp; 15 dakika, sıfır timestamp skew, refresh yok. İmza ardından canlı Account/Session eşleşmesi aranır. | [TOKENS], [LOGIN], [STORE], [AUTHCFG] |
| Role/ownership | Rol JWT claim'inden gelmez; DB'den çözülür. Protected write içindeki Account/Session SHARE kilitleri rol/status/revocation kontrolünü transaction'a bağlar. | [AUTHZ], [STORE] |
| İşlem izinleri | ADMIN Student/Course yönetir; Student yalnız kendi kaydını ve enrollments'ını okur. ADMIN kendi adına Student endpoint'ini kullanmaz; on-behalf POST ayrıdır. ADMIN da business kurallarını aşamaz. | [CRUD], [ENROLL], [LOOKUP] |

INSTRUCTOR role enum'u, nullable binding, internal provisioning ve assigned guard
vardır; ancak desteklenen operator CLI yalnız Instructor referansı oluşturur.
Assigned offering listesi ve tamamlanmış Instructor hesap ürün akışı yoktur.
Generic authentication altyapısının rolü tanıması F-10'un giderildiği anlamına gelmez.

## 5. Enrollment tutarlılığı ve DB

1. [Application service][APP] ilk facts snapshot'ını değerlendirir; bu rezervasyon değildir.
2. [Atomic adapter][ATOMIC] kendi REQUIRES_NEW / READ_COMMITTED transaction'ını açar.
3. Canlı actor kontrolü; offering FOR UPDATE; Student ve Course FOR SHARE.
4. [Reader][READER] duplicate ve doluluğu DB'den yeniden okur. Beklenen kilitlerden
   sonra actor yeniden doğrulanır; server clock ile start-inclusive/end-exclusive
   pencere, ACTIVE Student/Course/Offering, referanslar ve kapasite değerlendirilir.
5. Uygunsa insert RETURNING id; commit başarılı olmadan receipt dışarı çıkmaz.
   Unique pair violation duplicate rejection'a çevrilir; diğer DB hataları gizlenmez.

Saf [policy][POLICY] concurrency garantisi vermez. [Capacity change][CAPACITY]
aynı offering kilidini alır ve kapasiteyi retained enrollment sayısının altına
indirmez; bu internal method, ayrıca onaylanmış bir HTTP PATCH endpoint'i değildir.
DB CHECK yalnız capacity>0'ı sağlar; count<=capacity bütün yazıcıların kilit
protokolüne uymasına bağlıdır. Manuel SQL bu protokolü aşabilir.

| Migration | İlişki / koruma |
| --- | --- |
| [V1][V1] | `sis_technical.schema_info`; teknik marker, ürün tablosu değildir. |
| [V2][V2] | Student number/email_normalized unique; ACTIVE/INACTIVE check, UTF8 gereksinimi. |
| [V3][V3] | Department ← Course FK RESTRICT; normalized course code unique; finite positive NUMERIC credits, sabit akademik scale/max yok. |
| [V4][V4] | Course/Term/Instructor → Offering zorunlu FK; Offering ve Student → Enrollment; unique(student_id,course_offering_id); offering occupancy index; TIMESTAMPTZ ve end>start. |
| [V5][V5] | Account username ve nullable Student binding unique; Session → Account FK; expiry/revocation checks. |
| [V6][V6] | ADMIN/INSTRUCTOR/STUDENT role NOT NULL/check; Instructor → Account nullable unique FK. Mevcut Account'larda role yoksa fail; blanket default/backfill yok. |

Flyway validate-on-migrate, clean-disabled, baseline-on-migrate=false; Hibernate
DDL üretmez. Var olan migration'lar değiştirilmez. Volume veri kalıcılığı sağlar;
backup ve restore kanıtının yerine geçmez.

## 6. Sprint 4 adayları ve kanıt sınırları

PR #78: Browser → Nginx:8080 → backend:8080 → postgres:5432. Host erişimi loopback;
backend host portu yok. Java/Nginx non-root/read-only + tmpfs; scoped volume;
digest-pinned images; private secret zorunlu. [Compose][COMPOSE], [proxy][PROXY].
`/api/health` backend `/health`e gider; `/healthz` Nginx'i kontrol eder.
DB authenticated SQL health initial startup sırasını destekler; backend health
sonradan DB kaybını ölçmez. depends_on devamlı recovery garantisi değildir.
Image build/config kanıtı canlı S4-03-B startup/persistence kanıtı değildir.

PR #79: [Reporter][REPORTER] varsayılan online GitHub API kontrolünü dener; F79-4/F79-5 nedeniyle bu yol FAIL olur. Açık --offline yalnız bütünlük kontrolü yapar; orijinal ZIP'leri değiştirmeden
digest/CRC/member checksums, run/head/tested merge SHA, job/attempt/timestamp,
result JSON ve exact XML inventory kontrol eder. Run 49855260166 attempt2'den
altı inherited attempt1 + iki yeni attempt2 execution, toplam 126 test bir kez
sayılmıştır. Bu tarihsel artifact kaynağı `e692c231fce64f24099310319e5435336eb9a09f`, tested merge `7f847313b8aa70d0f9b988a750679fd529d1b7c9`dır. Güncel reporter HEAD'i `fc3be4a…`dir; 126-test sonucu yeni Docker HEAD'ine taşınmaz.
Unit/contract/browser/F-04 kategorileri bu raporda ayrıca MISSING EVIDENCE kalır.
Offline metadata signed attestation değildir; bağımsız provenance incelemesi gerekir.

S4-06-A: [Draft PR #81](https://github.com/mert494/student-information-system/pull/81) ile yayımlanmış provisional runner ve runbook, exact Playwright 1.66.0,
tek sentetik Chromium etkileşimi, worker 1/retry 0. Pozitif exit 0 ve kasıtlı assertion
exit1; JUnit/HTML/JSON doğrulandı. 105 unit testi korunur. Gerçek ürün, Linux/CI,
authentication fixture'ları ve önerilen 14 senaryo bu kanıtın dışında kalır.
[Harness kaynağı](https://github.com/mert494/student-information-system/blob/4c996468c5be4cb6f2d9eb6bdbd5b0c49d8cb09a/frontend/playwright.config.ts) yayımlanmıştır; üretilmiş browser raporları yerel kalır. Yayın formal tooling kabulü değildir.

## 7. Borçlar, trade-off'lar ve savunulacak sınırlar

- DB-backed session hızlı revocation/current role sağlar; her protected erişim DB'ye bağımlıdır.
- Pessimistic offering lock kontenjanı seri hale getirir; yoğun tek offering'de bekleme/throughput riski vardır. Ölçülmüş performans SLA'sı yoktur.
- Discovery findAll/filter yaklaşımı büyük katalog için ölçekleme borcudur; pagination/cache varmış gibi anlatılmaz.
- Memory-only token persistence riskini azaltır; reload login ve XSS riski devam eder. TLS/rate limit/key rotation ölçülmüş veya tamamlanmış değildir.
- JPA CRUD ile JDBC authoritative locking birlikte kullanılır; transaction protokolünün yeni yazıcılarda korunması gerekir.
- [QA raporundaki][QA] F-03/F-06/07/08/09/11/12 UI/accessibility bulguları final-scope disposition bekler; F-10 kabul edilmiş ertelemedir. Eski “nonblocking” kararı yeni final kabulü değildir.
- CI dependency reliability ve F-04 negatif evidence kabulü ayrıdır. SonarQube analizi/debt ölçümü yok; debt saati/yüzdesi icat edilmez.
- D-03 repeat provisioning, D-04 rubrik/Sonar seçimi, D-05 recovery, D-14 ürün E2E matrisi ve ekip kapasitesi/jüri süresi kararları açıktır. Resmî teslim 27 Aralık 2026; hedef feature freeze 25 Aralık, paket 26 Aralık (kullanıcı talebi).

Devamı: [Türkçe jüri soru-cevap](S4-15_JURY_QA_TR.md),
[demo ve ekip devri](S4-15_DEMO_AND_HANDOFF.md).

[ARCH]: ../sprint2/Architecture_Decisions_and_Contract_Mapping.md
[ENTRY]: ../../frontend/src/main.tsx
[UI]: ../../frontend/src/MvpApp.tsx
[API]: ../../frontend/src/api/sis.ts
[VITE]: ../../frontend/vite.config.ts
[POM]: ../../backend/pom.xml
[PG]: ../../backend/src/main/resources/application-postgres.properties
[DEFAULT]: ../../backend/src/main/resources/application-default.properties
[SEC]: ../../backend/src/main/java/com/example/sis/auth/AuthenticationSecurity.java
[AUTHZ]: ../../backend/src/main/java/com/example/sis/auth/AccountAuthorizationService.java
[TOKENS]: ../../backend/src/main/java/com/example/sis/auth/AccessTokens.java
[LOGIN]: ../../backend/src/main/java/com/example/sis/auth/AccountAuthenticationService.java
[STORE]: ../../backend/src/main/java/com/example/sis/auth/AccountSessionStore.java
[AUTHCFG]: ../../backend/src/main/java/com/example/sis/auth/AuthenticationConfiguration.java
[CRUD]: ../../backend/src/main/java/com/example/sis/api/http/StudentCourseHttpService.java
[ENROLL]: ../../backend/src/main/java/com/example/sis/api/http/EnrollmentHttpService.java
[LOOKUP]: ../../backend/src/main/java/com/example/sis/api/http/RuntimeLookupService.java
[APP]: ../../backend/src/main/java/com/example/sis/enrollment/application/EnrollmentApplicationService.java
[ATOMIC]: ../../backend/src/main/java/com/example/sis/enrollment/persistence/PostgresAtomicEnrollmentAdapter.java
[READER]: ../../backend/src/main/java/com/example/sis/enrollment/persistence/EnrollmentStateReader.java
[POLICY]: ../../backend/src/main/java/com/example/sis/enrollment/domain/CourseOfferingPolicy.java
[CAPACITY]: ../../backend/src/main/java/com/example/sis/enrollment/persistence/CourseOfferingPersistenceService.java
[V1]: ../../backend/src/main/resources/db/migration/V1__technical_baseline.sql
[V2]: ../../backend/src/main/resources/db/migration/V2__create_student.sql
[V3]: ../../backend/src/main/resources/db/migration/V3__create_department_course.sql
[V4]: ../../backend/src/main/resources/db/migration/V4__create_offering_enrollment.sql
[V5]: ../../backend/src/main/resources/db/migration/V5__create_account_session.sql
[V6]: ../../backend/src/main/resources/db/migration/V6__account_roles_instructor_link.sql
[COMPOSE]: https://github.com/mert494/student-information-system/blob/05090daf264ee849e73dd2d6d3d8af85fe563673/compose.yaml
[PROXY]: https://github.com/mert494/student-information-system/blob/05090daf264ee849e73dd2d6d3d8af85fe563673/frontend/nginx.conf
[REPORTER]: https://github.com/mert494/student-information-system/blob/fc3be4a6d7c725a9f8da9d24f7c875b7948fd85a/scripts/report_integration_evidence.py
[QA]: ../sprint3/Sprint3_QA_Acceptance_Report.md

18 Aralık kanıt yenilemesi: PR #78 güncel HEAD için [run50090335330](https://github.com/mert494/student-information-system/actions/runs/50090335330) 17 Aralık sorgusunda SUCCESS. Önceki yerel engine-unavailable kaydından sonra Barış image/nginx/runtime PASS raporladı; aşağıdaki exact-head sınırları geçerlidir. PR #79 run50092772013 SUCCESS; Ahmet COMMENT: F79-1 RESOLVED, F79-4/F79-5 MAJOR OPEN; Arda review PENDING. Jüri öncesi exact HEAD, tested merge, CI ve review tekrar okunmalı; bu tablo canlı durum kaynağı değildir.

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
