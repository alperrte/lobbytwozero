import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { MyParticipationsScreen } from "@/features/event";

export async function generateMetadata() {
  const t = await getTranslations("Event.meta");
  return { title: t("mine.title"), description: t("mine.description"), robots: { index: false, follow: false } };
}

/** Oturum sahibinin katılım geçmişini URL filtresini okuyabilen ekranla sunar. */
export default function MyEventsPage() {
  return (
    <Suspense>
      <MyParticipationsScreen />
    </Suspense>
  );
}
