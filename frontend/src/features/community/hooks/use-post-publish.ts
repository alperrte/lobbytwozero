"use client";

import { useState } from "react";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { releaseLocalImage, type LocalImage } from "../components/image-picker";
import { uploadPostImage } from "../services/community-api";
import { completePublish, failPublish, setPublishStage, startPublish, type PublishKind } from "../services/publish-flow";
import { useAction } from "./use-action";

/** Oluşan gönderi: kimliği, henüz yüklenmemiş görseller ve son yükleme hatası (yeniden deneme için tutulur). */
type PublishCreated = { postId: string; pending: LocalImage[]; uploadError?: unknown };

/** Yayın sonrası gidilecek, yerelleştirilmiş yönlendirici adresi. */
type Destination = Parameters<ReturnType<typeof useRouter>["push"]>[0];

/**
 * Gönderi/konu yayınlama akışı (gönderi oluşturma ve forum konusu ekranları aynı akışı kullanır). Sıra: önce gönderi
 * (JSON), sonra her görsel ayrı `multipart` isteğiyle, ekrandaki sırayla (sunucu `sortOrder`'ı yükleme sırasından verir).
 * Gönderi oluştuktan sonra form kilitlenir (mükerrer gönderi olmaz); görsel yükleme kısmen başarısız olursa yalnız eksik
 * görseller yeniden denenir. Başarı yalnız tüm istekler sunucu tarafından onaylandıktan sonra bildirilir ve `destination`a
 * gidilir; liste ekranı `usePublishHandoff` ile yükleme katmanını kaldırır.
 *
 * Dönüş: `locked` gönderi oluştuktan sonra form alanlarını kilitler; `done` tüm görsellerin yüklendiğini bildirir;
 * `created.uploadError` görsel hatasıdır; `publish.error` gönderi oluşturma hatasını taşır; `start` akışı başlatır.
 */
export function usePostPublish({
  images,
  setImages,
  create,
  destination,
  kind = "post"
}: {
  images: LocalImage[];
  setImages: (next: LocalImage[]) => void;
  create: () => Promise<{ id: string }>;
  destination: Destination;
  /** Katman ve başarı bildirimi metni: gönderi ya da forum konusu. */
  kind?: PublishKind;
}) {
  const router = useRouter();
  const [created, setCreated] = useState<PublishCreated | null>(null);

  const publish = useAction(async () => {
    let postId = created?.postId;
    const pending = created ? created.pending : images;
    if (!postId) {
      setPublishStage({ kind: "post" });
      postId = (await create()).id;
      setCreated({ postId, pending });
    }
    const failed: LocalImage[] = [];
    let uploadError: unknown;
    // Ekrandaki sıra = yükleme sırası = sunucudaki `sortOrder`.
    for (const [position, image] of pending.entries()) {
      setPublishStage({ kind: "image", current: position + 1, total: pending.length });
      try {
        await uploadPostImage(postId, image.file);
        releaseLocalImage(image);
      } catch (error) {
        failed.push(image);
        uploadError = error;
      }
    }
    setCreated({ postId, pending: failed, uploadError });
    setImages(failed);
    if (failed.length === 0) {
      completePublish(postId);
      router.push(destination);
    } else {
      // Gönderi oluştu ama bazı görseller yüklenemedi: katman kalkar, uyarı formda gösterilir; başarı bildirimi yok.
      failPublish();
    }
    return postId;
  });

  /** Tam ekran yükleme katmanını açar ve yayınlar; katman zaten açıksa ikinci yayın başlamaz. */
  async function start() {
    if (!startPublish(kind)) return;
    const result = await publish.run();
    if (!result.ok && !result.skipped) failPublish();
  }

  return {
    publish,
    created,
    locked: created !== null,
    done: created !== null && created.pending.length === 0,
    start
  };
}
