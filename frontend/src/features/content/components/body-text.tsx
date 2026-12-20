import { cn } from "@/shared/utils/cn";

/**
 * Düz metin gövde: boş satırla ayrılan bloklar paragraf olur, tek satır sonları korunur. HTML/Markdown yorumlanmaz.
 * `compact`: haber kartı ölçüsü (15 px, canlı önizleme); varsayılan detay sayfasının okuma ölçüsüdür.
 */
export function BodyText({ body, className, size = "base" }: { body: string; className?: string; size?: "base" | "compact" }) {
  const blocks = body.split(/\n\s*\n/).map((block) => block.replace(/^\n+|\n+$/g, "")).filter((block) => block.trim() !== "");
  return (
    <div
      className={cn(
        "wrap-break-word text-text-primary",
        size === "compact" ? "space-y-4 text-[0.9375rem] leading-7" : "space-y-5 text-base leading-[1.8]",
        className
      )}
    >
      {blocks.map((block, index) => (
        <p key={index} className="whitespace-pre-line">
          {block}
        </p>
      ))}
    </div>
  );
}
