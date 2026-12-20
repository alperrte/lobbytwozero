import { describe, expect, it } from "vitest";
import type { Viewer } from "../hooks/use-viewer";
import { permissionsFor } from "./content-permissions";

const OWNER = "11111111-1111-4111-8111-111111111111";
const OTHER = "22222222-2222-4222-8222-222222222222";

const viewer = (accountId: string | null, isAdmin = false): Viewer =>
  accountId ? { status: "authenticated", accountId, isAdmin, canModerate: isAdmin } : { status: "guest", accountId: null, isAdmin: false, canModerate: false };

type Subject = Parameters<typeof permissionsFor>[0];
const news = (patch: Partial<Subject> = {}): Subject => ({ type: "NEWS", authorId: OWNER, status: "PUBLISHED", campaign: null, ...patch });
const campaign = { startsAt: null, endsAt: "2027-01-01T00:00:00Z", status: "ACTIVE" } as Subject["campaign"];

describe("permissionsFor (yalnız arayüz ipucu; karar sunucuda)", () => {
  it("sahibi kendi yayımlanmış haberini düzenler ve siler; yayımlama yalnız taslakta", () => {
    expect(permissionsFor(news(), viewer(OWNER))).toEqual({ edit: true, publish: false, remove: true, feature: false, private: false });
    expect(permissionsFor(news({ status: "DRAFT" }), viewer(OWNER))).toMatchObject({ edit: true, publish: true, private: true });
  });

  it("misafir ve başka kullanıcı hiçbir yönetim yetkisi almaz", () => {
    for (const someone of [viewer(null), viewer(OTHER)]) {
      expect(permissionsFor(news(), someone)).toMatchObject({ edit: false, publish: false, remove: false, feature: false });
    }
  });

  it("yönetici başkasının haberini yönetemez, yalnız öne çıkarır", () => {
    expect(permissionsFor(news(), viewer(OTHER, true))).toEqual({ edit: false, publish: false, remove: false, feature: true, private: false });
  });

  it("resmî duyuruyu her yönetici yönetir; yönetici olmayan sahibi bile yönetemez", () => {
    expect(permissionsFor(news({ type: "ANNOUNCEMENT", authorId: OTHER }), viewer(OWNER, true))).toMatchObject({ edit: true, remove: true });
    expect(permissionsFor(news({ type: "ANNOUNCEMENT" }), viewer(OWNER))).toMatchObject({ edit: false, remove: false });
  });

  it("kaldırılmış içerik düzenlenemez ve silinemez; öne çıkarılamaz", () => {
    expect(permissionsFor(news({ status: "REMOVED" }), viewer(OWNER))).toMatchObject({ edit: false, remove: false, private: true });
    expect(permissionsFor(news({ status: "REMOVED" }), viewer(OTHER, true))).toMatchObject({ feature: false });
  });

  it("kampanyalı içeriği yalnız yönetici düzenler; sahibi yine silebilir", () => {
    expect(permissionsFor(news({ campaign }), viewer(OWNER))).toMatchObject({ edit: false, remove: true });
    expect(permissionsFor(news({ type: "ANNOUNCEMENT", campaign }), viewer(OTHER, true))).toMatchObject({ edit: true });
  });
});
