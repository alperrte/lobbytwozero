import { Suspense } from "react";
import { getTranslations } from "next-intl/server";
import { ForumTopicFormScreen } from "@/features/community";

export async function generateMetadata() {
  const t = await getTranslations("Community.meta");
  return { title: t("topicNew.title"), description: t("topicNew.description"), robots: { index: false, follow: false } };
}

export default async function NewForumTopicPage({ params }: { params: Promise<{ forumId: string }> }) {
  const { forumId } = await params;
  return (
    <Suspense>
      <ForumTopicFormScreen forumId={forumId} />
    </Suspense>
  );
}
