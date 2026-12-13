import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { EventCalendarScreen } from "@/features/event";

export async function generateMetadata() {
  const t = await getTranslations("Event.meta");
  return { title: t("calendar.title"), description: t("calendar.description"), robots: { index: false, follow: false } };
}

export default function EventCalendarPage() {
  return (
    <Suspense>
      <EventCalendarScreen />
    </Suspense>
  );
}
