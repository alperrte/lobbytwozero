"use client";

import { useState } from "react";
import { hardwareApi, type HardwareProfile } from "@/features/hardware";
import { recommendationApi } from "../services/recommendation-api";
import type { AssessmentRequest, HardwareAssessment } from "../types/recommendation";
import { useRecommendationMutation } from "./use-recommendation-mutation";
import { useRecommendationQuery } from "./use-recommendation-query";

/** Kullanıcının kendi bilgisayar profilleri. Profil yoksa boş dizi. */
export function useHardwareProfiles() {
  return useRecommendationQuery<HardwareProfile[]>("hardware:profiles", async (signal) => {
    const first = await hardwareApi.profiles(0, signal);
    const items = [...first.items];
    for (let page = 1; page < first.totalPages; page++) items.push(...(await hardwareApi.profiles(page, signal)).items);
    return items;
  }, { cache: true });
}

/** Tek oyun donanım değerlendirmesi (`POST /hardware/assessments`). Sonuç yalnız bellekte ve bu pencere açıkken tutulur. */
export function useAssessment() {
  const mutation = useRecommendationMutation();
  const [result, setResult] = useState<{ request: AssessmentRequest; assessment: HardwareAssessment }>();
  async function assess(request: AssessmentRequest) {
    const outcome = await mutation.run(() => recommendationApi.assessHardware(request));
    if (outcome?.ok) setResult({ request, assessment: outcome.value });
    return outcome;
  }
  return { ...mutation, result, assess, reset: () => setResult(undefined) };
}
