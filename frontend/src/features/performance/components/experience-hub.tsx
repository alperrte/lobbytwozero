"use client";

import { useState } from "react";
import { ExperienceDiscovery } from "./experience-discovery";
import { ExperienceShare } from "./experience-share";
import { MyExperiences } from "./my-experiences";
import { useComputers } from "./use-computers";

/** Player-declared experiences: share, discover similar systems, manage own reports. No desktop client required. */
export function ExperienceHub({ accountId }: { accountId: string }) {
  const [revision, setRevision] = useState(0);
  const { computers, loading } = useComputers(accountId);
  const bump = () => setRevision((value) => value + 1);
  return <div className="space-y-6">
    <ExperienceDiscovery accountId={accountId} computers={computers} computersLoading={loading} revision={revision} />
    <ExperienceShare accountId={accountId} computers={computers} computersLoading={loading} onPublished={bump} />
    <MyExperiences accountId={accountId} revision={revision} onChanged={bump} />
  </div>;
}
