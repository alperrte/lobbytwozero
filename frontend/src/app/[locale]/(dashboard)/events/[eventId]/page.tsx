import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { EventDetailScreen, isEventId, type EventNotice } from "@/features/event";

export async function generateMetadata() {
  const t = await getTranslations("Event.meta");
  return { title: t("detail.title"), description: t("detail.description"), robots: { index: false, follow: false } };
}

const NOTICES = ["created", "saved"] as const;

/** Etkinlik kimliğini doğrular ve yalnız tanınan işlem bildirimlerini detay ekranına iletir. */
export default async function EventPage({ params, searchParams }: { params: Promise<{ eventId: string }>; searchParams: Promise<{ notice?: string }> }) {
  const { eventId } = await params;
  const { notice } = await searchParams;
  if (!isEventId(eventId)) notFound();
  const initialNotice: EventNotice = NOTICES.find((value) => value === notice) ?? null;
  return (
    <Suspense>
      <EventDetailScreen key={eventId} eventId={eventId} initialNotice={initialNotice} />
    </Suspense>
  );
}
