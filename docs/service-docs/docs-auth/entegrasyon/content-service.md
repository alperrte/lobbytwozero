# CONTENT-SERVICE — AUTH ENTEGRASYONU

**Sahip:** Nisa · **Kod durumu:** Auth entegrasyonu uygulandı (hesap silme ucu çalışma kopyasında) · **Güncelleme:** 2026-11-29

## ÖZET

JWT doğrulaması, roller ve hesap silme ucu content-service'te uygulandı ve gerçek Auth ile yalıtılmış ortamda denendi. Auth sahibinden bir teyit ve ortak dev doğrulaması bekleniyor; iki servis çifti ortak servis aşamasına ertelendi.

## AUTH'TAN KULLANILANLAR

- Kullanıcı JWT'si ve `roles` claim'i (JWKS ile bu serviste doğrulanır)
- Servis token'ı doğrulaması: `/internal/events` (`events:ingest`) ve `/internal/v1/accounts/{accountId}` (`account:erase`)

## YAPILACAKLAR LİSTESİNİN DURUMU

- [x] **Rol kararı:** resmî duyuru yalnız `ADMIN`; kayıtlı kullanıcı kendi haberini yayımlar; `CONTENT_CREATOR` yalnız yüksek kota (CONT-17). Auth'ta değişiklik gerekmedi
- [x] JWT doğrulayıcı (JWKS) ve `ROLE_` eşlemesi
- [x] `DELETE /internal/v1/accounts/{accountId}` (`docs/api.md` → CONTENT). Dağıtılmış dev ortamında Auth sahibiyle doğrulama bekliyor
- [x] Admin ve Notification çiftleri için talepler yazıldı (aşağıda)
- [ ] Saklama istisnası teyidi ve ortak dev silme doğrulaması: [talep req-03](../../docs-content/auth-service/talep/req-03.md)

## AUTH'TA BEKLEYEN

- Şimdi: [talep req-03](../../docs-content/auth-service/talep/req-03.md) (teyit, doğrulama, `AUTH_EVENT_TARGETS` teyidi)
- Aşağıdaki iki çift **ortak servis aşamasında yapılacak:**
- `admin-service → content-service` `events:ingest`: [talep req-01](../../docs-content/auth-service/talep/req-01.md)
- `content-service → notification-service` `events:ingest`: [talep req-02](../../docs-content/auth-service/talep/req-02.md) (Notification sözleşmesi kabul edilince)
- Auth'taki mevcut `content-service` istemcisi yalnız `game-service` `game-identity:decision:read` içindir (GAME-26 taslağı); content-service bunu kullanmaz

## İLGİLİ BELGELER

`docs/service-docs/docs-auth/verilen-cevaplar/content-service/`, `docs/service-docs/docs-content/LTZ-NIS-CONT-19-Entegrasyon-Raporu.md`
