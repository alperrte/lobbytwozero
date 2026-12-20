import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";

/**
 * Topluluk → Haberler sekme satırının sağındaki ana eylem: "Haber Paylaş". Oval birincil düğme (dar ekranda yuvarlak ikon);
 * misafir de görür, editör giriş ister (sunucu yine 401 ile korur).
 */
export function ShareNewsLink() {
  const t = useTranslations("Content.feed");
  return (
    <Link
      href="/community/news/new"
      className="inline-flex min-h-10 min-w-10 items-center justify-center gap-1.5 rounded-full border border-primary bg-primary px-2.5 text-sm font-semibold sm:px-4 text-primary-foreground transition-colors hover:border-secondary hover:bg-secondary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
    >
      <Icon name="plus" className="size-4" />
      {/* Dar ekranda yalnız ikon (Topluluk "Gönderi oluştur" düğmesi gibi); ad ekran okuyucuya kalır. */}
      <span className="max-sm:sr-only">{t("share")}</span>
    </Link>
  );
}
