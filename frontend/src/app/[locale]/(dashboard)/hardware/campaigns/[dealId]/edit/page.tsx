import { DealEditScreen } from "@/features/hardware/components/deal-edit-screen";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

export const generateMetadata = () => buildPageMetadata("campaigns");
export default async function EditCampaignPage({ params }: { params: Promise<{ dealId: string }> }) {
  const { dealId } = await params;
  return <DealEditScreen postId={dealId} />;
}
