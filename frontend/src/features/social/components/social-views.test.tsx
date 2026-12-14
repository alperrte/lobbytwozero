import { fireEvent, render, screen, waitFor, within, renderHook } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { resetSocialMock, socialMockApi } from "../services/social-mock-store";
import { BlockedView } from "./blocked-view";
import { useFriendPresence } from "../hooks/use-friend-presence";
import { FriendsView } from "./friends-view";
import { ProfileSocialActions } from "./profile-social-actions";
import { RequestsView, SentRequestsView } from "./requests-view";

// Arkadaşlar sayfasına gömülen öneri paneli kendi testlerinde (features/recommendation) doğrulanır; burada oturum ve rıza
// çağrısı yapmaması için boş bileşenle değiştirilir.
vi.mock("@/features/recommendation", () => ({ FriendSuggestions: () => null }));
vi.mock("@/features/auth", () => ({ useSession: () => ({ me: { accountId: "00000000-0000-4000-8000-000000000001" } }) }));
const friendPresence = vi.fn();
vi.mock("../services/presence-api", () => ({ friendPresence: (ids: readonly string[]) => friendPresence(ids) }));
vi.mock("../services/social-api", async () => ({
  socialApi: (await import("../services/social-mock-store")).socialMockApi
}));
/** Ada göre arama sonucu: varsayılan olarak ilişkisiz bir oyuncu (kimlik 60). */
const search = vi.hoisted(() => ({ ids: ["00000000-0000-4000-8000-000000000060"] }));
vi.mock("../services/user-profiles", async () => {
  const { mockProfileCards } = await import("../services/social-mock-data");
  return {
    fetchProfileCards: async (ids: readonly string[]) => mockProfileCards(ids),
    searchProfileCards: async () => [...mockProfileCards(search.ids).values()]
  };
});

vi.mock("next/navigation", () => ({
  usePathname: () => "/tr/arkadaslar",
  useRouter: () => ({ replace: vi.fn(), push: vi.fn(), prefetch: vi.fn(), refresh: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));

/** "Arkadaş Ekle" penceresini açar (boş listedeki aynı adlı düğmeden önce gelen, sekmelerin yanındaki düğme). */
function openAddFriend() {
  fireEvent.click(screen.getAllByRole("button", { name: "Arkadaş Ekle" })[0]);
}

function renderView(view: ReactNode) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul" now={new Date()}>
      {view}
    </NextIntlClientProvider>
  );
}

function tab(name: RegExp) {
  return within(screen.getByRole("navigation", { name: "Arkadaşlık bölümleri" })).getByRole("link", { name });
}

beforeEach(() => {
  friendPresence.mockReset().mockResolvedValue({ online: [] });
  resetSocialMock({ latencyMs: 0 });
});

describe("Arkadaşlar sayfası", () => {
  it("arkadaş kartlarını, sekme sayılarını ve etkin sekmeyi gösterir", async () => {
    renderView(<FriendsView />);
    expect(await screen.findByRole("heading", { name: "Deniz", level: 3 })).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Arkadaşlarım", level: 1 })).toBeInTheDocument();
    await waitFor(() => expect(tab(/Arkadaşlar\s*24/)).toHaveAttribute("aria-current", "page"));
    expect(tab(/Gelen İstekler\s*3/)).not.toHaveAttribute("aria-current");
    expect(within(screen.getByRole("navigation", { name: "Sayfalar" })).getByRole("textbox", { name: "Sayfa numarası" })).toHaveValue("1");
  });

  it("arama yüklenen listeyi daraltır", async () => {
    renderView(<FriendsView />);
    await screen.findByRole("heading", { name: "Deniz", level: 3 });

    fireEvent.change(screen.getByRole("searchbox", { name: "Arkadaşlarında ara" }), { target: { value: "mert" } });
    expect(screen.getAllByRole("article")).toHaveLength(1);
    expect(screen.getByRole("heading", { name: "Mert", level: 3 })).toBeInTheDocument();

  });

  it("arama ilk sayfada olmayan arkadaşı da bulur ve ilk sayfaya döner", async () => {
    renderView(<FriendsView />);
    await screen.findByRole("heading", { name: "Deniz", level: 3 });
    const pager = await screen.findByRole("navigation", { name: "Sayfalar" });
    fireEvent.click(within(pager).getByRole("button", { name: "Sonraki" }));
    fireEvent.change(screen.getByRole("searchbox", { name: "Arkadaşlarında ara" }), { target: { value: "deniz" } });
    expect(screen.getByRole("heading", { name: "Deniz", level: 3 })).toBeInTheDocument();
    expect(within(screen.getByRole("navigation", { name: "Sayfalar" })).getByRole("button", { name: "Sonraki" })).toBeDisabled();
  });

  it("yeni davet kodu üretimi iptalden sonra düşerse geçersiz kodu ekranda bırakmaz", async () => {
    renderView(<FriendsView />);
    openAddFriend();
    expect(await screen.findByText("7KX4M-9QBTR")).toBeInTheDocument();
    const create = vi
      .spyOn(socialMockApi, "createInviteCode")
      .mockRejectedValueOnce(new ApiHttpError(503, {}));

    fireEvent.click(screen.getByRole("button", { name: "Yeni kod oluştur" }));
    const dialog = screen.getByRole("dialog", { name: "Davet kodu yenilensin mi?" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Yeni kod oluştur" }));

    expect(await within(dialog).findByText("Sosyal servis şu an yanıt vermiyor. Biraz sonra tekrar dene.")).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText("7KX4M-9QBTR")).not.toBeInTheDocument());
    expect(screen.getByText("Henüz etkin bir davet kodun yok.")).toBeInTheDocument();
    create.mockRestore();
  });

  it("aramada zaten arkadaş olan kişiye istek düğmesi göstermez", async () => {
    search.ids = ["00000000-0000-4000-8000-000000000002"];
    renderView(<FriendsView />);
    openAddFriend();
    await screen.findByRole("heading", { name: "Deniz", level: 3 });
    fireEvent.change(screen.getByRole("searchbox", { name: "Kullanıcı adı ya da görünen ad" }), { target: { value: "deniz" } });
    fireEvent.click(screen.getByRole("button", { name: "Ara" }));
    expect(await screen.findByText("Arkadaşın")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Deniz kullanıcısına istek gönder" })).not.toBeInTheDocument();
    search.ids = ["00000000-0000-4000-8000-000000000060"];
  });

  it("kullanıcı adıyla arayıp istek gönderir", async () => {
    renderView(<FriendsView />);
    openAddFriend();
    await screen.findByRole("heading", { name: "Deniz", level: 3 });
    fireEvent.change(screen.getByRole("searchbox", { name: "Kullanıcı adı ya da görünen ad" }), { target: { value: "sarp" } });
    fireEvent.click(screen.getByRole("button", { name: "Ara" }));
    fireEvent.click(await screen.findByRole("button", { name: "Sarp kullanıcısına istek gönder" }));
    expect(await screen.findByText(/Arkadaşlık isteği gönderildi/)).toBeInTheDocument();
    await waitFor(() => expect(tab(/Gönderilenler\s*3/)).toBeInTheDocument());
    expect(await screen.findByText("Gönderildi")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Sarp kullanıcısına istek gönder" })).not.toBeInTheDocument();
  });

  it("arkadaşları sayfa başına 20 gösterir ve sayfa değiştirir", async () => {
    renderView(<FriendsView />);
    await screen.findByRole("heading", { name: "Deniz", level: 3 });
    const pager = await screen.findByRole("navigation", { name: "Sayfalar" });
    expect(screen.getAllByRole("heading", { level: 3 })).toHaveLength(20);
    fireEvent.click(within(pager).getByRole("button", { name: "Sonraki" }));
    expect(screen.queryByRole("heading", { name: "Deniz", level: 3 })).not.toBeInTheDocument();
    expect(screen.getAllByRole("heading", { level: 3 })).toHaveLength(4);
    expect(within(pager).getByRole("button", { name: "Sonraki" })).toBeDisabled();
  });

  it("arkadaş kartındaki ad oyuncu profiline bağlanır", async () => {
    renderView(<FriendsView />);
    const link = await screen.findByRole("link", { name: "Deniz" });
    expect(link.getAttribute("href")).toMatch(/^\/tr\/oyuncular\/[0-9a-f-]{36}$/);
  });

  it("menüden arkadaşlıktan çıkarma onay ister, sonra kartı kaldırır ve duyurur", async () => {
    renderView(<FriendsView />);
    fireEvent.click(await screen.findByRole("button", { name: "Deniz için diğer işlemler" }));
    const menu = screen.getByRole("menu");
    expect(within(menu).getByRole("menuitem", { name: "Profili Gör" }).getAttribute("href")).toMatch(/^\/tr\/oyuncular\/[0-9a-f-]{36}$/);
    fireEvent.click(within(menu).getByRole("menuitem", { name: "Arkadaşlıktan Çıkar" }));

    const dialog = screen.getByRole("dialog", { name: "Arkadaşlıktan çıkarılsın mı?" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Arkadaşlıktan Çıkar" }));

    await waitFor(() => expect(screen.queryByRole("heading", { name: "Deniz", level: 3 })).not.toBeInTheDocument());
    expect(await screen.findByText("Deniz arkadaş listenden çıkarıldı.")).toBeInTheDocument();
    await waitFor(() => expect(tab(/Arkadaşlar\s*23/)).toBeInTheDocument());
  });

  it("'Mesaj Gönder' mesajlar sayfasında o kişiyle birebir sohbeti açar", async () => {
    renderView(<FriendsView />);
    const card = (await screen.findByRole("heading", { name: "Deniz", level: 3 })).closest("article")!;
    const message = within(card).getByRole("link", { name: "Deniz ile mesajlaş" });
    expect(message.getAttribute("href")).toMatch(/^\/tr\/mesajlar\?to=[0-9a-f-]{36}$/);
  });

  it("davet koduyla ekleme biçim ve sunucu hatasını alana bağlar, başarıda alanı temizler", async () => {
    renderView(<FriendsView />);
    openAddFriend();
    await screen.findByRole("heading", { name: "Deniz", level: 3 });
    const input = screen.getByRole("textbox", { name: "Arkadaşının davet kodu" });
    const submit = screen.getByRole("button", { name: "İstek Gönder" });

    fireEvent.change(input, { target: { value: "abc" } });
    fireEvent.click(submit);
    expect(await screen.findByText("Davet kodu 10 karakter olmalı.")).toBeInTheDocument();
    expect(input).toHaveAttribute("aria-invalid", "true");

    fireEvent.change(input, { target: { value: "DENZ1-PKYS2" } });
    fireEvent.click(submit);
    expect(await screen.findByText("Bu kullanıcıyla zaten arkadaşsınız.")).toBeInTheDocument();
    expect(input).toHaveValue("DENZ1-PKYS2");

    fireEvent.change(input, { target: { value: "sarp7-q2m4k" } });
    fireEvent.click(submit);
    await waitFor(() => expect(input).toHaveValue(""));
    expect(await screen.findByText(/Arkadaşlık isteği gönderildi/)).toBeInTheDocument();
    await waitFor(() => expect(tab(/Gönderilenler\s*3/)).toBeInTheDocument());
  });

  it("başarıdan sonra gelen hata eski 'gönderildi' bandını kaldırır; iki çelişkili mesaj aynı anda görünmez", async () => {
    renderView(<FriendsView />);
    openAddFriend();
    await screen.findByRole("heading", { name: "Deniz", level: 3 });
    const input = screen.getByRole("textbox", { name: "Arkadaşının davet kodu" });
    const submit = screen.getByRole("button", { name: "İstek Gönder" });

    fireEvent.change(input, { target: { value: "sarp7-q2m4k" } });
    fireEvent.click(submit);
    expect(await screen.findByText(/Arkadaşlık isteği gönderildi/)).toBeInTheDocument();

    fireEvent.change(input, { target: { value: "ZZZZZ-ZZZZZ" } });
    fireEvent.click(submit);
    expect(await screen.findByText("Bu davet kodu bulunamadı ya da artık kullanılamıyor.")).toBeInTheDocument();
    expect(screen.queryByText(/Arkadaşlık isteği gönderildi/)).not.toBeInTheDocument();
  });

  it("biçim hatası da eski 'gönderildi' bandını kaldırır", async () => {
    renderView(<FriendsView />);
    openAddFriend();
    await screen.findByRole("heading", { name: "Deniz", level: 3 });
    const input = screen.getByRole("textbox", { name: "Arkadaşının davet kodu" });
    const submit = screen.getByRole("button", { name: "İstek Gönder" });

    fireEvent.change(input, { target: { value: "sarp7-q2m4k" } });
    fireEvent.click(submit);
    expect(await screen.findByText(/Arkadaşlık isteği gönderildi/)).toBeInTheDocument();

    fireEvent.change(input, { target: { value: "abc" } });
    fireEvent.click(submit);
    expect(await screen.findByText("Davet kodu 10 karakter olmalı.")).toBeInTheDocument();
    expect(screen.queryByText(/Arkadaşlık isteği gönderildi/)).not.toBeInTheDocument();
  });
});

describe("İstekler sayfası", () => {
  it("gelen isteği kabul edince listeden düşer ve arkadaş sayısı artar", async () => {
    renderView(<RequestsView />);
    const accept = await screen.findByRole("button", { name: "Nova isteğini kabul et" });
    expect(screen.queryByRole("list", { name: "Gönderilen arkadaşlık istekleri" })).not.toBeInTheDocument();
    fireEvent.click(accept);
    await waitFor(() => expect(screen.queryByRole("button", { name: "Nova isteğini kabul et" })).not.toBeInTheDocument());
    expect(await screen.findByText("Nova artık arkadaşın.")).toBeInTheDocument();
    await waitFor(() => expect(tab(/Arkadaşlar\s*25/)).toBeInTheDocument());
    expect(tab(/Gelen İstekler\s*2/)).toBeInTheDocument();
  });

  it("gönderilen isteği iptal eder", async () => {
    renderView(<SentRequestsView />);
    fireEvent.click(await screen.findByRole("button", { name: "Barış kullanıcısına gönderdiğin isteği iptal et" }));
    expect(await screen.findByText("Barış kullanıcısına gönderilen istek iptal edildi.")).toBeInTheDocument();
  });
});

describe("Engellenenler sayfası", () => {
  it("engeli onayla kaldırır; Vazgeç hiçbir şey yapmaz", async () => {
    renderView(<BlockedView />);
    const unblock = await screen.findByRole("button", { name: "Engeli kaldır: Engellenen oyuncu #00000050" });

    fireEvent.click(unblock);
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Vazgeç" }));
    expect(screen.getByRole("button", { name: "Engeli kaldır: Engellenen oyuncu #00000050" })).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Engeli kaldır: Engellenen oyuncu #00000050" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Engeli Kaldır" }));
    await waitFor(() => expect(screen.queryByRole("button", { name: "Engeli kaldır: Engellenen oyuncu #00000050" })).not.toBeInTheDocument());
    expect(await screen.findByText("Engellenen oyuncu #00000050 kullanıcısının engeli kaldırıldı.")).toBeInTheDocument();
  });

  it("ad gelmediği için arama sunmaz", async () => {
    renderView(<BlockedView />);
    await screen.findByRole("button", { name: "Engeli kaldır: Engellenen oyuncu #00000050" });
    expect(screen.queryByRole("searchbox")).not.toBeInTheDocument();
  });
});

describe("Oyuncu profilindeki sosyal düğmeler", () => {
  const show = (suffix: string, name: string) =>
    renderView(<ProfileSocialActions userId={`00000000-0000-4000-8000-0000000000${suffix}`} username={null} displayName={name} />);

  it("ilişkisi olmayan kişiye istek gönderir ve gönderildi durumuna geçer", async () => {
    show("60", "Sarp");
    fireEvent.click(await screen.findByRole("button", { name: "Arkadaş Ekle" }));
    expect(await screen.findByText("Gönderildi")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Arkadaş Ekle" })).not.toBeInTheDocument();
  });

  it("arkadaşta mesaj bağlantısı ve çıkarma seçeneği sunar; profil satırı yoktur", async () => {
    show("02", "Deniz");
    expect(await screen.findByRole("link", { name: "Deniz ile mesajlaş" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Deniz için diğer işlemler" }));
    const menu = screen.getByRole("menu");
    expect(within(menu).getByRole("menuitem", { name: "Arkadaşlıktan Çıkar" })).toBeInTheDocument();
    expect(within(menu).getByRole("menuitem", { name: "Engelle" })).toBeInTheDocument();
    expect(within(menu).queryByRole("menuitem", { name: "Profili Gör" })).not.toBeInTheDocument();
  });

  it("gelen istekte kabul ve ret düğmelerini gösterir", async () => {
    show("30", "Nova");
    fireEvent.click(await screen.findByRole("button", { name: "Kabul Et" }));
    expect(await screen.findByRole("link", { name: "Nova ile mesajlaş" })).toBeInTheDocument();
  });

  it("engellenen kişide yalnız engeli kaldırma sunar", async () => {
    show("50", "Engelli");
    expect(await screen.findByRole("button", { name: "Engeli Kaldır" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Engelli için diğer işlemler" })).not.toBeInTheDocument();
  });
});

describe("arkadaşların çevrimiçi durumu", () => {
  it("çevrimiçi olan ve olmayan arkadaş kartında yazar", async () => {
    friendPresence.mockImplementation(async (ids: readonly string[]) => ({ online: ids.slice(0, 1) }));
    renderView(<FriendsView />);

    expect(await screen.findAllByText("Çevrimiçi")).toHaveLength(1);
    expect(screen.getAllByText("Çevrimdışı").length).toBeGreaterThan(0);
  });

  it("durum öğrenilemezse çevrimdışı denmez", async () => {
    friendPresence.mockRejectedValue(new Error("down"));
    renderView(<FriendsView />);

    await waitFor(() => expect(friendPresence).toHaveBeenCalled());
    expect(screen.queryByText("Çevrimiçi")).not.toBeInTheDocument();
    expect(screen.queryByText("Çevrimdışı")).not.toBeInTheDocument();
  });

  it("çevrimiçi arkadaş başka sayfadayken de listenin başına gelir", async () => {
    // Sorgulanan son kimlik: tüm arkadaşlar sorulursa 24. arkadaş, yani 2. sayfadaki biri.
    friendPresence.mockImplementation(async (ids: readonly string[]) => ({ online: ids.slice(-1) }));
    renderView(<FriendsView />);

    await waitFor(() => expect(friendPresence).toHaveBeenLastCalledWith(expect.objectContaining({ length: 24 })));
    await waitFor(() => expect(within(screen.getAllByRole("article")[0]).getByText("Çevrimiçi")).toBeInTheDocument());
  });

  it("50'den çok arkadaşta durum parça parça sorulur", async () => {
    const ids = Array.from({ length: 120 }, (_, index) => `id-${index}`);
    friendPresence.mockImplementation(async (part: readonly string[]) => ({ online: part.slice(0, 1) }));
    const { result } = renderHook(() => useFriendPresence(ids));

    await waitFor(() => expect(result.current).toEqual(new Set(["id-0", "id-50", "id-100"])));
    expect(friendPresence.mock.calls.map(([part]) => part.length)).toEqual([50, 50, 20]);
  });
});
