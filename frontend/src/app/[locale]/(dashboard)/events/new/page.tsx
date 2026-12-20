import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { EventFormScreen } from "@/features/event";

export async function generateMetadata() {
  const t = await getTranslations("Event.meta");
  return { title: t("create.title"), description: t("create.description"), robots: { index: false, follow: false } };
}

/** Formu mevcut bir etkinliği yüklemeden oluşturma kipinde açar. */
export default function NewEventPage() {
  return (
    <Suspense>
      <EventFormScreen mode="create" />
    </Suspense>
  );
}
