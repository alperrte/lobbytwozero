import type { Viewer } from "../hooks/use-viewer";
import type { ContentDetail } from "../types/content.types";

/**
 * İçeriğin yönetim yetkisi (yalnız arayüz ipucu; karar content-service'tedir, CONT-19 §2). Ayrı modüldedir: editör ve kartlar
 * bunu kullanırken detay ekranının bütün modülünü (galeri, yorumlar…) yüklemez.
 *
 * Kurallar: haberi yalnız sahibi, resmî duyuruyu her yönetici yönetir (yönetici başkasının haberini yönetemez, yalnız öne
 * çıkarır); kaldırılmış içerik düzenlenemez/silinemez; kampanyalı içeriği yalnız yönetici düzenler, sahibi yine silebilir.
 */
export function permissionsFor(detail: Pick<ContentDetail, "type" | "authorId" | "status" | "campaign">, viewer: Viewer) {
  const isOwner = viewer.accountId !== null && viewer.accountId === detail.authorId;
  // Yönetici başkasının haberini yönetemez; resmî duyuruyu her yönetici yönetir.
  const manages = detail.type === "ANNOUNCEMENT" ? viewer.isAdmin : isOwner;
  const editable = manages && detail.status !== "REMOVED" && (detail.campaign === null || viewer.isAdmin);
  return {
    edit: editable,
    publish: editable && detail.status === "DRAFT",
    remove: manages && detail.status !== "REMOVED",
    feature: viewer.isAdmin && detail.status === "PUBLISHED"
  };
}
