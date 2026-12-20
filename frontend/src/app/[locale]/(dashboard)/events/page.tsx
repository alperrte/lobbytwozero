import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { EventsHomeScreen } from "@/features/event";

export async function generateMetadata() {
  const t = await getTranslations("Event.meta");
  return { title: t("home.title"), description: t("home.description"), robots: { index: false, follow: false } };
}

/** Liste filtreleri URL üzerinden okunduğu için istemci ekranını Suspense sınırında açar. */
export default function EventsPage() {
  return (
    <Suspense>
      <EventsHomeScreen />
    </Suspense>
  );
}
