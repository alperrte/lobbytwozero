import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { EventFormScreen, isEventId } from "@/features/event";

export async function generateMetadata() {
  const t = await getTranslations("Event.meta");
  return { title: t("edit.title"), description: t("edit.description"), robots: { index: false, follow: false } };
}

/** Geçersiz kimlikleri form yüklenmeden eler. Sahiplik kontrolü etkinlik okunduktan sonra yapılır. */
export default async function EditEventPage({ params }: { params: Promise<{ eventId: string }> }) {
  const { eventId } = await params;
  if (!isEventId(eventId)) notFound();
  return (
    <Suspense>
      <EventFormScreen mode="edit" eventId={eventId} />
    </Suspense>
  );
}
