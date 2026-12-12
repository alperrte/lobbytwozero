import { describe, expect, it, vi } from "vitest";
import { LIMITS } from "./content.schema";
import { classifyFiles, dimensionsAllowed, fileSignature, prepareImages, sniffImageKind } from "./image-validation";

const JPEG = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 0, 0, 0, 0, 0, 0, 0]);
const PNG = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0]);

function file(name: string, bytes: Uint8Array, type: string, size?: number): File {
  const created = new File([bytes as BlobPart], name, { type, lastModified: 1 });
  if (size !== undefined) Object.defineProperty(created, "size", { value: size });
  return created;
}

describe("görsel ön doğrulaması", () => {
  it("gerçek biçimi ilk baytlardan tanır", () => {
    expect(sniffImageKind(JPEG)).toBe("jpeg");
    expect(sniffImageKind(PNG)).toBe("png");
    expect(sniffImageKind(new Uint8Array([0x47, 0x49, 0x46]))).toBe("other");
  });

  it("boyut sınırları: 6000 px kenar ve 12 milyon piksel", () => {
    expect(dimensionsAllowed(4000, 3000)).toBe(true);
    expect(dimensionsAllowed(6001, 10)).toBe(false);
    expect(dimensionsAllowed(4000, 3001)).toBe(false);
    expect(dimensionsAllowed(0, 10)).toBe(false);
  });

  it("boş, tür, boyut, yinelenen ve kalan yer kontrollerini sırayla uygular", () => {
    const ok = file("a.jpg", JPEG, "image/jpeg");
    const { candidates, rejected } = classifyFiles(
      [
        file("bos.png", new Uint8Array(), "image/png"),
        file("anim.gif", JPEG, "image/gif"),
        file("buyuk.jpg", JPEG, "image/jpeg", LIMITS.imageBytes + 1),
        ok,
        file("a.jpg", JPEG, "image/jpeg"),
        file("b.png", PNG, "image/png")
      ],
      new Set(),
      1
    );
    expect(candidates).toEqual([ok]);
    expect(rejected.map((item) => item.reason)).toEqual(["empty", "type", "size", "duplicate", "count"]);
    expect(fileSignature(ok)).toBe("a.jpg|12|1");
  });

  it("uzantısı yanıltan dosyayı ve çözülemeyen ya da çok büyük görseli reddeder", async () => {
    vi.stubGlobal("URL", Object.assign(URL, { revokeObjectURL: vi.fn() }));
    const decode = vi
      .fn()
      .mockResolvedValueOnce({ url: "blob:1", width: 1200, height: 800 })
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce({ url: "blob:3", width: 7000, height: 100 });
    const result = await prepareImages(
      [file("gercek.jpg", JPEG, "image/jpeg"), file("sahte.png", new Uint8Array([1, 2, 3, 4]), "image/png"), file("bozuk.png", PNG, "image/png"), file("dev.png", PNG, "image/png")],
      [],
      0,
      decode
    );
    expect(result.added).toHaveLength(1);
    expect(result.added[0]).toMatchObject({ width: 1200, height: 800, altTr: "", altEn: "" });
    expect(result.rejected.map((item) => [item.name, item.reason])).toEqual([
      ["sahte.png", "type"],
      ["bozuk.png", "unreadable"],
      ["dev.png", "dimensions"]
    ]);
    vi.unstubAllGlobals();
  });

  it("sunucudaki görseller kalan yere sayılır", async () => {
    const result = await prepareImages([file("a.jpg", JPEG, "image/jpeg")], [], LIMITS.images, vi.fn());
    expect(result.added).toEqual([]);
    expect(result.rejected).toEqual([{ name: "a.jpg", reason: "count" }]);
  });
});
