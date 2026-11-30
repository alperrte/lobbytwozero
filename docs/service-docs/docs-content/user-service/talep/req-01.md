# User Talebi 01 — Misafir için toplu açık profil kartı

> Tarih: 2026-11-29 · Gönderen: Nisa (content-service) → `user-service` (**Kerem**)
> Durum: **AÇIK — User'da uygulanmadı.**
> Gereksinim: **CONT-19** (user-service ile entegrasyon), CONT-01/02 ve content kararı K1 (`docs/service-docs/docs-content/decisions/CONT-19-entegrasyon-kararlari.md`).
> Doğrulama tabanı: `main` `e5dc7b17` alınmış `feature/content-service`. Sonraki `main` commit'leri (`13d826f6`'ya kadar) user-service'i değiştirmiyor.

## İhtiyaç ve gerekçe

**İhtiyaç:** oturum açmamış ziyaretçinin, bir listedeki yazarların herkese açık kartlarını **tek istekte** alabilmesi.
**Gerekçe:** haber listesi misafire açıktır ve karar K1'e göre yazar adı misafire de gösterilir. Bugün toplu uç oturum ister; kalan tek yol yazar başına tekil istektir (sayfa başına en çok 50), bu da `docs/web-rules.md`'nin toplu okuma kuralına aykırıdır ve production'daki IP sınırını tüketir.

## 1. Bugün var olan ve yeterli olanlar

| İhtiyaç | Uç | Sonuç |
| --- | --- | --- |
| Detayda ad (misafir ve üye) | `GET /api/v1/user/profiles/{userId}` | Yeterli |
| Listede ad (üye) | `POST /api/v1/user/profiles/batch` (≤ 50) | Yeterli |
| Gizlenmesi gereken hesap | `404` / yanıttan atlama (yasaklı, devre dışı, silinmeyi bekleyen, silinmiş) | Yeterli |
| E-posta sızmaması | İki yanıtta da e-posta alanı yok | Yeterli |
| **Listede ad (misafir)** | Toplu uç `401` | **Eksik** |

**Kanıt** (2026-11-29 yalıtılmış gerçek servis denemesi; gerçek Auth, User, Content, Gateway): misafir tekil uçtan görünen adı `200` aldı; üye toplu uçtan `200` aldı; **misafirin toplu isteği doğrudan User'da ve Gateway üzerinden `401` döndü**. Gerçek Auth yasaklamasından sonra tekil uç `404` ve toplu yanıt boş oldu; silme bekleme süresinde de profil `404` oldu. Kod: `PublicProfileController.batch` (`member(token)`), `infrastructure/config/SecurityConfig.PUBLIC_ENDPOINTS` (toplu yol yok).

## 2. İstenen sözleşme (ÖNERİ; biçim User sahibinin kararıdır)

Tercih edilen: mevcut ucun misafire de açılması (`PUBLIC_ENDPOINTS`'e `POST /api/v1/user/profiles/batch`); istek ve yanıt biçimi **değişmez**. Ayrı bir anonim yol tercih edilirse content için fark etmez.

İstek (kimlik başlığı ve çerez yok):

```http
POST /api/v1/user/profiles/batch
Content-Type: application/json

{ "userIds": ["0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66", "0198a3c2-8c2f-7d44-9a55-3f1c2b4d5e66"] }
```

Yanıt `200` (gösterilemeyen kimlik sessizce atlanır):

```json
{ "items": [ { "userId": "0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66", "username": "ornek_oyuncu", "displayName": "Örnek Oyuncu", "avatar": null } ] }
```

## 3. Güvenlik gereksinimleri

- Misafir yanıtı yalnız `userId`, `username`, `displayName`, `avatar` taşır (User kararı K5'teki temel kart). E-posta, hesap durumu ve profil ayrıntısı dönmez.
- Görünürlük kuralı değişmez (K6): yasaklı, devre dışı, silinmeyi bekleyen ve silinmiş hesap atlanır; neden ayırt edilmez. Misafirde engel filtresi uygulanacak izleyici yoktur.
- Geçersiz ya da süresi dolmuş token misafir sayılmaz (`401`); servis token'ı `401`.
- En çok 50 kimlik, gövde sınırı (16 KB) ve `Cache-Control: no-store, private` korunur.
- Numaralandırma/tarama: Gateway'deki `PublicRateLimitFilter` `/api/v1/user/profiles/` önekini kapsadığından bu yol da IP sınırına girer; sınır değerinin yeterliliği User sahibince değerlendirilmelidir. Arama ucu misafire **açılmaz** (K5).
- Gateway'de çerezsiz isteğin CSRF istemeden geçtiği canlı olarak doğrulanmalıdır (bugünkü denemede istek User'a ulaşıp `401` aldı).

## 4. Content tarafının hazırlığı

**Hazır; bu talep için content kodu değişmez.** Liste kartı misafire `authorId` verir; sayfa üst sınırı 50'dir (`ContentProductDecisionsHttpIntegrationTest`). Arayüz kuralları: `docs/service-docs/docs-content/LTZ-NIS-CONT-19-Arayuz-Sozlesmesi.md` §2. `docs/api.md` → USER “Toplu profil kartı” kaydında tüketicilere content ekranlarının eklenmesi de istenir.

## 5. Kabul kriterleri

1. Oturumsuz istek `200` döner; yanıt yalnız temel kart alanlarını taşır; istek sırası korunur.
2. Yasaklı, devre dışı, silinmeyi bekleyen ve var olmayan kimlikler yanıtta yoktur; yanıt nedeni sızdırmaz.
3. Oturumlu çağrının bugünkü davranışı (engel filtresi dahil) değişmez.
4. 51 kimlik `400`; geçersiz token `401`.
5. Gateway üzerinden çerezsiz çağrı `200` döner.
6. `docs/api.md` → USER kaydı güncellenir.

**Cevap:** kabul, başka bir sözleşme önerisi ya da gerekçeli ret. Ret durumunda content kararı K1 misafir listesi için yeniden değerlendirilecektir.
