# EarthquakeCheck — Teknik Özellikler ve Mimari Dokümantasyonu

## 1. Proje Özeti

**EarthquakeCheck**, bina bilgilerini (yapım yılı, kat sayısı, adres/koordinat) alarak deprem güvenliği açısından bir değerlendirme üreten bir **Spring Boot REST API** projesidir. TÜBİTAK 2209-A programı kapsamında geliştirilmiştir.

Uygulama şu temel işlevleri yerine getirir:

- Bina deprem güvenlik değerlendirmesi (A–F risk sınıfı ve güvenlik yüzdesi)
- Adres → koordinat dönüşümü (geocoding)
- Konuma göre PGA (Peak Ground Acceleration) verisi sorgulama
- İletişim formu mesajlarının kaydı ve admin yönetimi
- Admin yetkisiyle PGA verisi toplu içe aktarma (XLSX)
- Üretim ortamında Docker + PostgreSQL + Nginx ile dağıtım

Frontend ayrı bir repoda (`earthquake-check-frontend`, React) tutulur; bu repo yalnızca backend API'sini kapsar.

---

## 2. Kullanılan Teknolojiler

### 2.1 Çekirdek Platform

| Teknoloji | Sürüm / Not |
|-----------|-------------|
| **Java** | 17 |
| **Spring Boot** | 3.4.5 |
| **Maven** | Bağımlılık ve derleme yönetimi |
| **Lombok** | Boilerplate kod azaltma (`@Data`, `@RequiredArgsConstructor`, `@Builder`) |

### 2.2 Spring Modülleri

| Modül | Kullanım Amacı |
|-------|----------------|
| `spring-boot-starter-web` | REST API, servlet katmanı |
| `spring-boot-starter-data-jpa` | ORM, repository katmanı |
| `spring-boot-starter-validation` | Bean Validation (`@NotNull`, `@Min`, `@Max` vb.) |
| `spring-boot-starter-security` | Yetkilendirme, admin token filtresi |
| `spring-boot-starter-test` | Birim ve entegrasyon testleri |
| `spring-boot-devtools` | Geliştirme profili (`dev`) |

### 2.3 Veritabanı ve Migrasyon

| Teknoloji | Kullanım Amacı |
|-----------|----------------|
| **PostgreSQL 15** | Kalıcı veri saklama (dev ve prod) |
| **Flyway** | Şema migrasyonları (`db/migration/V1`–`V5`) |
| **Hibernate** | JPA implementasyonu; `ddl-auto=validate` |

### 2.4 Güvenlik ve Performans

| Kütüphane | Kullanım Amacı |
|-----------|----------------|
| **Bucket4j** (`bucket4j_jdk17-core` 8.14) | IP tabanlı rate limiting (token bucket) |
| **Caffeine** | Rate limit bucket önbelleği |
| **Spring Security** | Stateless güvenlik zinciri, rol tabanlı erişim |

### 2.5 API Dokümantasyonu ve Veri İşleme

| Kütüphane | Kullanım Amacı |
|-----------|----------------|
| **springdoc-openapi** 2.8.9 | Swagger UI / OpenAPI (dev'de açık, prod'da kapalı) |
| **Apache POI** 5.4.1 | XLSX dosyası okuma (PGA veri import) |

### 2.6 Dağıtım ve Altyapı

| Teknoloji | Kullanım Amacı |
|-----------|----------------|
| **Docker** | Çok aşamalı imaj derleme (`Dockerfile`) |
| **Docker Compose** | `db`, `app`, `frontend` servis orkestrasyonu |
| **Nginx** | Reverse proxy, `/api/` → backend, `/` → frontend |
| **Cloudflare** | `CF-Connecting-IP` başlığı ile gerçek istemci IP'si |

### 2.7 Harici Servisler

| Servis | Kullanım Amacı |
|--------|----------------|
| **Nominatim (OpenStreetMap)** | Türkiye odaklı adres → koordinat geocoding |

---

## 3. Mimari Yapı

### 3.1 Genel Mimari

Proje **katmanlı mimari (Layered Architecture)** ve **domain odaklı paketleme** prensiplerini izler:

```
┌─────────────────────────────────────────────────────────┐
│                    İstemci (React SPA)                   │
└──────────────────────────┬──────────────────────────────┘
                           │ HTTPS
┌──────────────────────────▼──────────────────────────────┐
│              Nginx Gateway (reverse proxy)               │
│         /api/* → app:8081    / → frontend:80             │
└──────────────────────────┬──────────────────────────────┘
                           │
┌──────────────────────────▼──────────────────────────────┐
│                   Spring Boot Uygulaması                 │
│  ┌─────────────┐  ┌──────────────┐  ┌────────────────┐  │
│  │  Filter     │  │  Controller  │  │  Global        │  │
│  │  (RateLimit │→ │  (REST API)  │→ │  Exception     │  │
│  │  + Security)│  └──────┬───────┘  │  Handler       │  │
│  └─────────────┘         │          └────────────────┘  │
│                    ┌─────▼──────┐                        │
│                    │  Service   │                        │
│                    │  (İş Mantığı)│                       │
│                    └─────┬──────┘                        │
│              ┌───────────┼───────────┐                 │
│              │           │           │                 │
│        ┌─────▼────┐ ┌────▼────┐ ┌────▼─────┐           │
│        │Repository│ │RestTemp.│ │  Event   │           │
│        │  (JPA)   │ │(Nominatim)│ Publisher │           │
│        └─────┬────┘ └─────────┘ └──────────┘           │
└──────────────┼──────────────────────────────────────────┘
               │
┌──────────────▼──────────────────────────────────────────┐
│              PostgreSQL (earthquakecheck şeması)         │
└─────────────────────────────────────────────────────────┘
```

### 3.2 Tasarım Prensipleri

- **Controller ince, Service kalın:** HTTP katmanı yalnızca istek/yanıt dönüşümü yapar; iş kuralları servis katmanındadır.
- **DTO / Entity ayrımı:** API giriş-çıkış modelleri (`DTO` paketi) ile kalıcılık modelleri (`model` paketi) ayrılmıştır.
- **Arayüz + implementasyon:** Servisler interface üzerinden tanımlanır (`EvaluationService` → `EvaluationServiceImpl`).
- **Profil bazlı konfigürasyon:** `dev`, `prod` profilleri farklı güvenlik ve loglama ayarları kullanır.
- **Stateless güvenlik:** Oturum tutulmaz; admin yetkisi `X-Admin-Token` başlığı ile sağlanır.

### 3.3 Paket Yapısı

```
com.example.EarthquakeCheck
├── EarthquakeCheckApplication.java    # Giriş noktası
├── config/                            # Konfigürasyon
│   ├── AsyncConfig.java               # Async thread pool
│   ├── CorsProperties.java            # CORS ayarları
│   ├── DatabaseInitializer.java       # Başlangıç verisi
│   ├── ProductionSecurityValidator.java
│   ├── RestTemplateConfig.java
│   ├── WebConfig.java                 # CORS registry
│   ├── ratelimit/                     # Rate limiting altyapısı
│   └── security/                      # Spring Security
├── controller/                        # REST uç noktaları
├── DTO/                               # API veri transfer nesneleri
├── entity/                            # Ek entity tanımları (PgaValue)
├── event/                             # Domain olayları
├── exception/                         # GlobalExceptionHandler
├── model/                             # JPA entity'leri
├── repository/                        # Spring Data JPA
├── service/                           # İş mantığı arayüzleri
│   └── impl/                          # Servis implementasyonları
└── util/                              # Yardımcı sınıflar (XlsxFileValidator)
```

---

## 4. Yazılımsal Katmanlar

### 4.1 Controller Katmanı

| Controller | Base Path | Açıklama |
|------------|-----------|----------|
| `BuildingController` | `/api/building` | Bina CRUD (admin) ve değerlendirme (herkese açık) |
| `GeoLocationController` | `/api/geolocation` | Adres → koordinat |
| `PGAController` | `/api/pga` | Konuma göre PGA sorgusu |
| `ContactController` | `/api/contact` | İletişim mesajları (kullanıcı + admin) |
| `ImportDataController` | `/api/import` | PGA XLSX içe aktarma (admin) |

Tüm public endpoint'ler `@Valid` ile girdi doğrulaması kullanır; admin endpoint'leri Spring Security `ROLE_ADMIN` gerektirir.

### 4.2 Service Katmanı

| Servis | Sorumluluk |
|--------|------------|
| `EvaluationServiceImpl` | Deprem güvenlik skoru hesaplama, bina ve sonuç kaydı |
| `NominatimGeocodingService` | OSM Nominatim ile adres geocoding |
| `GeoLocationServiceImpl` | Geocoding servisini controller'a sunar |
| `PGAServiceImpl` | Grid tabanlı PGA sorgusu ve en yakın koordinat bulma |
| `ImportDataServiceImpl` | XLSX'ten toplu PGA import (paralel batch) |
| `BuildingManagementServiceImpl` | Admin bina kayıt/güncelleme |
| `ContactMessageServiceImpl` | İletişim mesajı CRUD, domain event yayını |
| `AdminAuthorizationServiceImpl` | Admin token doğrulama |

### 4.3 Repository Katmanı

Spring Data JPA repository'leri:

- `BuildingRepository` — bina kayıtları
- `EvaluationResultRepository` — değerlendirme sonuçları
- `PgaValueRepository` — PGA grid verisi; yakındaki noktaların sorgusu
- `ContactMessageRepository` — iletişim mesajları (sayfalama destekli)

### 4.4 Filtre ve Middleware Katmanı

İstek işleme sırası (özet):

1. `IpRateLimitingFilter` — IP bazlı istek sınırlama
2. `AdminTokenAuthenticationFilter` — `X-Admin-Token` ile admin kimliği
3. Spring Security `SecurityFilterChain` — endpoint yetkilendirme
4. Controller → Service → Repository

---

## 5. Veri Modeli

### 5.1 Veritabanı Şeması (Flyway)

Şema adı: `earthquakecheck`

| Tablo | Açıklama |
|-------|----------|
| `building` | Bina envanteri (adres, yıl, tip, kat, koordinat) |
| `evaluation_result` | Değerlendirme sonuçları (`building_id` FK, cascade delete) |
| `pga_value` | PGA grid verisi (lat, lon, dd1–dd4) |
| `contact_messages` | İletişim formu mesajları (UUID PK, durum, zaman damgası) |

Migrasyon dosyaları:

- `V1__init_schema.sql` — temel tablolar
- `V2__create_pga_value_table.sql` — PGA tablosu ve indeks
- `V3__add_floor_count_to_building.sql` — kat sayısı alanı
- `V4__create_contact_messages_table.sql` — iletişim tablosu
- `V5__add_pga_lat_long_unique_constraint.sql` — PGA benzersizlik kısıtı
- `V6__widen_building_address.sql` — Adres sütunu 500 karakter

### 5.2 Entity İlişkileri

```
Building (1) ──────< (N) EvaluationResult
```

`Building` ↔ `EvaluationResult` ilişkisi `@ManyToOne` / `@OneToMany` ile modellenmiştir. Her değerlendirme bir binaya bağlıdır ve veritabanında kalıcı olarak saklanır.

---

## 6. İş Mantığı ve Algoritmalar

### 6.1 Deprem Güvenlik Değerlendirmesi

`EvaluationServiceImpl.evaluateBuilding()` akışı:

1. **Koordinat çözümleme:** İstekte `latitude`/`longitude` varsa kullanılır, yoksa `address` Nominatim ile aranır. Adres bulunamazsa **422** döner; varsayılan konumla not verilmez.
2. **Deprem tehlikesi:** Konuma en yakın tablo noktasının DD-2 (50 yılda aşılma olasılığı %10) en büyük yer ivmesi okunur. Tablo kapsamı dışında 422, tablo boşsa 503 döner.
3. **Puan (`ScoringModel`):** `puan = 100 - (yıl + kat) * konum katsayısı`

   | Yapım yılı | Düşülen | Kat sayısı | Düşülen |
   |---|---|---|---|
   | 1975 öncesi | 45 | 0–3 | 3 |
   | 1975–1997 | 40 | 4–6 | 8 |
   | 1998–2006 | 22 | 7–10 | 14 |
   | 2007–2018 | 10 | 11 ve üstü | 20 |
   | 2019 ve sonrası | 5 | | |

   Konum katsayısı 0,10 g ve altında 0,6; 0,60 g ve üstünde 1,4; arada doğrusal.
4. **Harf notu:** ≥ 90 A, ≥ 75 B, ≥ 60 C, ≥ 45 D, ≥ 30 E, altı F.
5. **Yanıt:** Not ile birlikte `yearPoints`, `floorPoints`, `locationPoints` ve `peakGroundAcceleration` döner. 100 ile üç etkinin toplamı puana eşittir.
6. **Kayıt:** Adres, koordinat, yapım yılı, kat sayısı ve sonuç veritabanında saklanır. Adres ve koordinat loglanmaz.

> **Not:** Ağırlıklar temsilidir ve bir inşaat mühendisi tarafından onaylanmamıştır. Zemin sınıfı, sıvılaşma ve fay uzaklığı ayrıca hesaplanmaz.

### 6.2 Geocoding Algoritması

`NominatimGeocodingService`:

1. Adres normalizasyonu (Türkçe kısaltmalar: mah., cad., sk. vb.)
2. Nominatim API çağrısı (`countrycodes=tr`, `accept-language=tr`)
3. Aday sonuçlar için **eşleşme skoru** hesaplama:
   - Token örtüşme oranı
   - Kapı numarası bonusu/cezası
   - `house`/`building` tipi bonusu
4. En yüksek skorlu sonuç seçilir; `minMatchScore` eşiğinin altındaysa reddedilir
5. Kararlar yapılandırılmış log ile kaydedilir (`geocodingDecision`)

Eşik değeri ortam değişkeni ile ayarlanır: `GEOCODING_NOMINATIM_MIN_MATCH_SCORE` (varsayılan: `0.45`)

### 6.3 PGA Sorgulama

`PGAServiceImpl`:

0,1° aralıklı tabloda konumun çevresindeki noktalar sorgulanır ve en yakını döner.

### 6.4 PGA Veri İçe Aktarma

`ImportDataServiceImpl`:

- Apache POI ile XLSX okuma (max 500.000 satır, 10 MB güvenlik limiti)
- Eski kayıtların silinmesi ve yenilerin yazılması tek işlemde yapılır; hata olursa eski veri kalır
- Zip bomb koruması (`ZipSecureFile` limitleri)

---

## 7. API Uç Noktaları

### 7.1 Herkese Açık

| Method | Endpoint | Açıklama |
|--------|----------|----------|
| `POST` | `/api/building/evaluate` | Deprem güvenlik değerlendirmesi |
| `POST` | `/api/geolocation/coordinates` | Adres → koordinat |
| `GET` | `/api/pga/value?lat=&lon=` | PGA sorgusu (query param) |
| `POST` | `/api/pga/value` | PGA sorgusu (JSON body) |
| `POST` | `/api/contact/messages` | İletişim mesajı gönder |
| `GET` | `/actuator/health` | Sağlık kontrolü |

### 7.2 Admin (X-Admin-Token gerekli)

| Method | Endpoint | Açıklama |
|--------|----------|----------|
| `POST` | `/api/building` | Bina kaydı oluştur |
| `PUT` | `/api/building/{id}` | Bina güncelle |
| `POST` | `/api/import/pga` | PGA XLSX içe aktar |
| `GET` | `/api/contact/admin/messages` | Mesajları listele (sayfalı) |
| `PATCH` | `/api/contact/admin/messages/{id}/read` | Mesajı okundu işaretle |

### 7.3 Örnek Değerlendirme İsteği

```json
POST /api/building/evaluate
{
  "yearBuilt": 1995,
  "floorCount": 8,
  "address": "Kadıköy Moda Caddesi No:15 İstanbul",
  "buildingType": "betonarme"
}
```

### 7.4 Örnek Yanıt

```json
{
  "id": 42,
  "riskClass": "C",
  "message": "Orta duzey guvenlik. Detayli teknik inceleme planlanmali.",
  "safetyGradePercentage": 68,
  "evaluatedAt": "2026-07-05T18:30:00"
}
```

---

## 8. Güvenlik Mimarisi

### 8.1 Kimlik Doğrulama

- **Stateless oturum:** `SessionCreationPolicy.STATELESS`
- **Admin token:** `X-Admin-Token` HTTP başlığı; `APP_ADMIN_TOKEN` ortam değişkeninden okunur
- Geçerli token → `ROLE_ADMIN` yetkisi Spring Security context'e yazılır
- CSRF koruması API için devre dışı (stateless REST)

### 8.2 Yetkilendirme Matrisi

| Kaynak | Erişim |
|--------|--------|
| Değerlendirme, geocoding, PGA, iletişim (POST) | Herkese açık |
| Bina CRUD, import, admin iletişim | `ROLE_ADMIN` |
| Swagger UI | Dev'de açık, prod'da kapalı |

### 8.3 Üretim Güvenlik Doğrulaması

`ProductionSecurityValidator` (`@Profile("prod")`) uygulama başlarken kontrol eder:

- `APP_ADMIN_TOKEN` tanımlı ve varsayılan değerden farklı
- Token en az 32 karakter
- `DB_PASSWORD` tanımlı

Bu kontroller başarısız olursa uygulama başlamaz.

### 8.4 CORS

- İzin verilen origin'ler `CORS_ALLOWED_ORIGINS` ile yapılandırılır
- Dev: `http://localhost:3000`
- Prod: `https://earthquakecheck.mehmeterenozden.com`
- Credentials desteklenir (`allow-credentials=true`)

---

## 9. Rate Limiting

**Bucket4j** token bucket algoritması ile IP bazlı istek sınırlama uygulanır. Bucket'lar **Caffeine** önbelleğinde tutulur.

### 9.1 Politika Türleri

| Politika | Varsayılan Limit | Hedef Endpoint'ler |
|----------|------------------|-------------------|
| **STRICT** | 10 istek / dakika | `POST /api/building/evaluate` |
| **RELAXED** | 60 istek / dakika | `/api/**` (genel) |
| **CONTACT** | 5 istek / saat | `POST /api/contact/messages` |
| **IMPORT** | 2 istek / saat | `POST /api/import/**` |

### 9.2 Yanıt Başlıkları

Limit aşıldığında `429 Too Many Requests` döner; yanıtta şu başlıklar bulunur:

- `X-Rate-Limit-Limit`
- `X-Rate-Limit-Remaining`
- `X-Rate-Limit-Reset`
- `Retry-After`

Prod ortamında `CF-Connecting-IP` ve `X-Forwarded-For` başlıkları güvenilir proxy IP aralıklarından geliyorsa gerçek istemci IP'si olarak kullanılır.

---

## 10. Hata Yönetimi

`GlobalExceptionHandler` (`@RestControllerAdvice`) standart JSON hata yanıtları üretir:

| Exception | HTTP Status | Açıklama |
|-----------|-------------|----------|
| `MethodArgumentNotValidException` | 400 | Alan bazlı validasyon hataları |
| `HttpMessageNotReadableException` | 400 | Geçersiz JSON |
| `ResponseStatusException` | Değişken | İş mantığı hataları |
| `DataAccessException` | 503 | Veritabanı erişim hatası |
| `Exception` | 500 | Beklenmeyen sunucu hatası |

Tüm yanıtlar `timestamp`, `status`, `error`, `details` alanlarını içerir.

---

## 11. Test Altyapısı

Proje kapsamlı test setine sahiptir:

| Test Sınıfı | Kapsam |
|-------------|--------|
| `EvaluationServiceImplTest` | Değerlendirme algoritması birim testleri |
| `BuildingRequestValidationTest` | DTO validasyon kuralları |
| `BuildingSecurityIntegrationTest` | Güvenlik entegrasyonu |
| `ContactSecurityIntegrationTest` | İletişim endpoint güvenliği |
| `ImportSecurityIntegrationTest` | Import endpoint yetkilendirme |
| `BuildingControllerRateLimitTest` | Rate limit davranışı |
| `GeoLocationControllerValidationTest` | Geocoding girdi doğrulama |
| `NominatimGeocodingServiceSmokeTest` | Geocoding servis smoke testi |
| `RateLimitPolicyResolverTest` | Politika çözümleme |
| `TrustedIpMatcherTest` | Proxy IP eşleştirme |
| `ProductionSecurityValidatorTest` | Prod güvenlik doğrulama |
| `AdminAuthorizationServiceImplTest` | Admin token doğrulama |
| `XlsxFileValidatorTest` | Dosya validasyonu |

---

## 12. Dağıtım Mimarisi

### 12.1 Docker Compose Topolojisi

```
┌─────────────────────────────────────────────────────┐
│                  nginx_internal ağı                  │
│  ┌──────────────┐         ┌──────────────────────┐  │
│  │   frontend   │         │   earthquakecheck-app │  │
│  │  (React SPA) │         │   (Spring Boot :8081) │  │
│  └──────────────┘         └──────────┬───────────┘  │
└──────────────────────────────────────┼───────────────┘
                                       │
                            ┌──────────▼───────────┐
                            │  earthquakecheck-net   │
                            │  ┌────────────────┐  │
                            │  │ earthquakecheck-db│  │
                            │  │ (PostgreSQL 15)  │  │
                            │  └────────────────┘  │
                            └──────────────────────┘
```

### 12.2 Dockerfile (Çok Aşamalı Derleme)

1. **Builder:** `maven:3.9.9-eclipse-temurin-17-alpine` → `mvn package -Pproduction`
2. **Runtime:** `eclipse-temurin:17-jre-alpine` → non-root `spring` kullanıcısı, port `8081`

### 12.3 Nginx Yönlendirme

- `location /api/` → `earthquakecheck-app:8081`
- `location /` → `earthquakecheck-frontend:80`
- `client_max_body_size 12m` (dosya yükleme için)
- Cloudflare `CF-Connecting-IP` başlığı iletilir

### 12.4 Deploy Script

`deploy/scripts/server-deploy.sh` otomatik olarak:

1. `.env` dosyası oluşturur/doğrular
2. Docker imajlarını derler ve servisleri başlatır
3. Güvenlik checklist'ini curl ile çalıştırır
4. PGA verisini admin token ile içe aktarır
5. Frontend container'ını deploy eder

---

## 13. Ortam Profilleri

| Profil | Aktivasyon | Özellikler |
|--------|------------|------------|
| **dev** | Varsayılan (`SPRING_PROFILES_ACTIVE=dev`) | SQL logları, DEBUG seviyesi, Swagger açık, localhost PostgreSQL |
| **prod** | Docker / `SPRING_PROFILES_ACTIVE=prod` | Swagger kapalı, INFO logları, güvenlik doğrulama, proxy IP güveni |

### 13.1 Önemli Ortam Değişkenleri

| Değişken | Açıklama |
|----------|----------|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL bağlantısı |
| `APP_ADMIN_TOKEN` | Admin API token (min. 32 karakter) |
| `CORS_ALLOWED_ORIGINS` | İzin verilen frontend origin'leri |
| `GEOCODING_NOMINATIM_MIN_MATCH_SCORE` | Geocoding eşik değeri |
| `RATE_LIMIT_*` | Rate limit kapasite, süre ve path ayarları |
| `RATE_LIMIT_TRUSTED_PROXY_IPS` | Güvenilir proxy IP aralıkları |

---

## 14. Olay Tabanlı Mimari

İletişim mesajı oluşturulduğunda `ContactMessageCreatedEvent` yayınlanır. Bu yapı, ileride e-posta bildirimi veya webhook entegrasyonu eklemek için genişletilebilir bir temel sağlar (`ApplicationEventPublisher`).

---

## 15. Bilinen Sınırlamalar ve Gelecek Geliştirmeler

| Konu | Mevcut Durum | Hedef |
|------|--------------|-------|
| Puan ağırlıkları | Temsilî | Bir inşaat mühendisinin onayı |
| Swagger | Prod'da kapalı | İsteğe bağlı internal erişim |
| E-posta bildirimi | Event yayınlanıyor, handler yok | İletişim mesajı e-posta uyarısı |
| Actuator | Yalnızca health endpoint | Metrik ve izleme genişletmesi |
| Frontend | Ayrı repo | Bu dokümantasyon backend kapsamındadır |

---

## 16. Hızlı Başlangıç

```bash
# Geliştirme ortamı
cp .env.example .env   # Değerleri doldurun
mvn spring-boot:run

# Üretim (Docker)
docker compose --env-file .env up -d --build
```

API varsayılan port: **8081**

Swagger UI (dev): `http://localhost:8081/swagger-ui/index.html`

---

*Son güncelleme: Temmuz 2026 — Proje mevcut kod tabanına göre hazırlanmıştır.*
