import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import * as validation from "../schemas/image-validation";
import type { PendingImage } from "../schemas/image-validation";
import type { ContentImage } from "../types/content.types";
import { ImageManager } from "./image-manager";

// Dosya çözümleme (boyut/biçim) image-validation.test.ts'te sınanır; burada yalnız arayüz davranışı ölçülür.
vi.mock("../schemas/image-validation", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../schemas/image-validation")>()),
  prepareImages: vi.fn()
}));

const RULES = "En çok 6 görsel · JPG ya da PNG · dosya başına en çok 2 MB · kenar en çok 6000 px";
const ID = "33333333-3333-4333-8333-333333333333";

const remote = (index: number): ContentImage =>
  ({ id: `img-${index}`, contentId: ID, width: 800, height: 450, sortOrder: index, src: `https://ltz.example/${index}.png`, altTr: null, altEn: null }) as ContentImage;

const pending = (index: number): PendingImage => ({
  key: `p-${index}`,
  file: new File(["x"], `ozel-dosya-adi-${index}.png`, { type: "image/png" }),
  url: `blob:pending-${index}`,
  width: 1920,
  height: 1080,
  altTr: "",
  altEn: ""
});

function Harness({ initialRemote = [], initialPending = [], hideRights = false }: { initialRemote?: ContentImage[]; initialPending?: PendingImage[]; hideRights?: boolean }) {
  const [remoteImages, setRemote] = useState(initialRemote);
  const [pendingImages, setPending] = useState(initialPending);
  return (
    <ImageManager
      title="Yeni sezon"
      remote={remoteImages}
      pending={pendingImages}
      hideRights={hideRights}
      onAdd={(added) => setPending((previous) => [...previous, ...added])}
      onRemoveRemote={(id) => setRemote((previous) => previous.filter((image) => image.id !== id))}
      onRemovePending={(key) => setPending((previous) => previous.filter((image) => image.key !== key))}
    />
  );
}

function mount(props: Parameters<typeof Harness>[0] = {}) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <Harness {...props} />
    </NextIntlClientProvider>
  );
}

const fileInput = (container: HTMLElement) => container.querySelector<HTMLInputElement>('input[type="file"]')!;
const cards = () => screen.queryAllByRole("listitem");

beforeEach(() => vi.clearAllMocks());

describe("ImageManager (Haber Paylaş ve resmî duyuru için aynı tasarım)", () => {
  it("boş durumda sınır metni, 0 / 6 sayacı ve seçme düğmesi görünür", () => {
    const { container } = mount();
    expect(screen.getByText(RULES)).toBeInTheDocument();
    expect(screen.getByText("0 / 6 görsel")).toBeInTheDocument();
    expect(screen.getByText("Görsel seç")).toBeInTheDocument();
    expect(fileInput(container)).toBeEnabled();
    expect(fileInput(container)).toHaveAttribute("accept", "image/jpeg,image/png");
    expect(screen.queryByRole("list")).not.toBeInTheDocument();
    expect(screen.getByText(tr.Content.images.rights)).toBeInTheDocument();
  });

  it("resmî duyuruda yalnız hak uyarısı gizlenir; sınır metni ve sayaç aynen kalır", () => {
    mount({ hideRights: true });
    expect(screen.queryByText(tr.Content.images.rights)).not.toBeInTheDocument();
    expect(screen.getByText(RULES)).toBeInTheDocument();
    expect(screen.getByText("0 / 6 görsel")).toBeInTheDocument();
  });

  it("seçilen görseller sırayla eklenir; ilk görsel kapak; kartta dosya adı ya da teknik bilgi yoktur, yalnız kaldırma düğmesi vardır", async () => {
    vi.mocked(validation.prepareImages).mockResolvedValue({ added: [pending(1), pending(2)], rejected: [] });
    const { container } = mount();
    fireEvent.change(fileInput(container), { target: { files: [pending(1).file, pending(2).file] } });

    await waitFor(() => expect(cards()).toHaveLength(2));
    expect(screen.getByText("2 / 6 görsel")).toBeInTheDocument();
    const [first, second] = cards();
    expect(within(first).getByText("Kapak")).toBeInTheDocument();
    expect(within(second).queryByText("Kapak")).not.toBeInTheDocument();
    for (const card of cards()) {
      expect(card).not.toHaveTextContent(/ozel-dosya-adi|\.png|1920|1080|MB|px/);
      expect(within(card).queryByRole("textbox")).not.toBeInTheDocument();
      expect(within(card).getAllByRole("button")).toHaveLength(1);
    }
    expect(within(first).getByRole("img")).toHaveAttribute("src", "blob:pending-1");
    expect(within(second).getByRole("img")).toHaveAttribute("src", "blob:pending-2");
  });

  it("kaldırınca kart gider, sayaç düşer ve kapak sıradaki görsele geçer", () => {
    mount({ initialRemote: [remote(0)], initialPending: [pending(1)] });
    expect(screen.getByText("2 / 6 görsel")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "1. görseli kaldır" }));
    expect(cards()).toHaveLength(1);
    expect(screen.getByText("1 / 6 görsel")).toBeInTheDocument();
    expect(within(cards()[0]).getByText("Kapak")).toBeInTheDocument();
  });

  it("6 görsele ulaşınca seçim ve sürükle-bırak kapanır; düğme sınırı bildirir", () => {
    const { container } = mount({ initialRemote: [remote(0), remote(1)], initialPending: [1, 2, 3, 4].map(pending) });
    expect(screen.getByText("6 / 6 görsel")).toBeInTheDocument();
    expect(fileInput(container)).toBeDisabled();
    expect(screen.getByText("Görsel sınırı doldu").closest("label")).toHaveAttribute("aria-disabled", "true");

    const zone = screen.getByText(RULES).parentElement!;
    fireEvent.drop(zone, { dataTransfer: { files: [pending(7).file] } });
    expect(validation.prepareImages).not.toHaveBeenCalled();
    expect(cards()).toHaveLength(6);
  });

  it("reddedilen dosyalar nedeniyle listelenir; kabul edilenler yine eklenir", async () => {
    vi.mocked(validation.prepareImages).mockResolvedValue({ added: [pending(1)], rejected: [{ name: "fazla.png", reason: "count" }] });
    const { container } = mount({ initialRemote: [0, 1, 2, 3, 4].map(remote) });
    fireEvent.change(fileInput(container), { target: { files: [pending(1).file, new File(["x"], "fazla.png", { type: "image/png" })] } });
    expect(await screen.findByRole("alert")).toHaveTextContent("fazla.png: en çok 6 görsel eklenebilir.");
    expect(screen.getByText("6 / 6 görsel")).toBeInTheDocument();
    expect(validation.prepareImages).toHaveBeenCalledWith(expect.any(Array), [], 5);
  });
});
