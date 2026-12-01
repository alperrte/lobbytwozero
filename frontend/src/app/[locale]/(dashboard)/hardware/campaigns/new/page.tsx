import { DealCreateScreen } from "@/features/hardware/components/deal-create-screen";
import { buildPageMetadata } from "@/shared/lib/seo/page-metadata";

export const generateMetadata = () => buildPageMetadata("campaigns");
export default function NewCampaignPage() {
  return <DealCreateScreen />;
}
