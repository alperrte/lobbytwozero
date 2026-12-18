import { GuestOnly, HomeCta, HomeFeatures, HomeFeed, HomeForYou, HomeHero, HomeNews, HomePopular, HomeTop, HomeWelcome, MemberOnly } from "@/features/home";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

export const generateMetadata = () => buildPageMetadata("home");

/**
 * Ana sayfa (herkese açık, indekslenebilir). Solda ana içerik, geniş ekranda sağda yapışkan "Canlı akış" sütunu; dar ekranda
 * akış ana içeriğin altına iner. Hero ve özellikler sunucuda üretilir; oyun, haber ve akış kendi verisini okur ve boş/hatalıysa
 * kendiliğinden düşer. Girişli kullanıcıda hero yerine kişisel şerit ve "Sana özel" şeridi gelir; tanıtım blokları ve kapanış çağrısı yalnız misafire gösterilir.
 */
export default function HomePage() {
  return (
    <div className="grid gap-8 lg:grid-cols-[minmax(0,1fr)_21rem] lg:items-start xl:grid-cols-[minmax(0,1fr)_24rem]">
      <div className="min-w-0 space-y-12 sm:space-y-16">
        <HomeTop guest={<HomeHero />} member={<HomeWelcome />} />
        <GuestOnly>
          <HomeFeatures />
        </GuestOnly>
        <MemberOnly>
          <HomeForYou />
        </MemberOnly>
        <HomePopular />
        <HomeNews />
        <GuestOnly>
          <HomeCta />
        </GuestOnly>
      </div>
      <HomeFeed />
    </div>
  );
}
