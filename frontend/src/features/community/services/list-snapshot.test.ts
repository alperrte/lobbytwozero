import { beforeEach, describe, expect, it } from "vitest";
import {
  dropListSnapshot,
  invalidateListSnapshots,
  LIST_SNAPSHOT_TTL_MS,
  loadListSnapshot,
  rememberListScroll,
  saveListSnapshot
} from "./list-snapshot";

beforeEach(() => invalidateListSnapshots());

describe("liste anlık görüntüsü", () => {
  it("yüklenmiş sayfaları ve son kaydırma konumunu saklar; liste güncellemesi konumu ezmez", () => {
    saveListSnapshot("feed", [{ id: "a" }], "next", 0);
    rememberListScroll("feed", 640);
    saveListSnapshot("feed", [{ id: "a" }, { id: "b" }], null, 0);
    expect(loadListSnapshot("feed")).toMatchObject({ items: [{ id: "a" }, { id: "b" }], nextCursor: null, scrollY: 640 });
  });

  it("ömrü dolan, düşürülen ya da geçersiz kılınan görüntü kullanılmaz", () => {
    saveListSnapshot("feed", [], null, 0);
    expect(loadListSnapshot("feed", Date.now() + LIST_SNAPSHOT_TTL_MS + 1)).toBeUndefined();
    saveListSnapshot("feed", [], null, 0);
    dropListSnapshot("feed");
    expect(loadListSnapshot("feed")).toBeUndefined();
    saveListSnapshot("a", [], null, 0);
    saveListSnapshot("b", [], null, 0);
    invalidateListSnapshots();
    expect(loadListSnapshot("a")).toBeUndefined();
    expect(loadListSnapshot("b")).toBeUndefined();
  });
});
