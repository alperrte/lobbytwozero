import { DealDetailScreen } from "@/features/hardware/components/deal-detail";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

export const generateMetadata = () => buildPageMetadata("campaigns");
export default async function CampaignDetailPage({ params }: { params: Promise<{ dealId: string }> }) {
  const { dealId } = await params;
  return <DealDetailScreen postId={dealId} />;
}
