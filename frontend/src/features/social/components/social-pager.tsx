import { Pager } from "@/shared/components/ui/pager";
import type { PagedList } from "../hooks/use-paged-social-list";
import { LoadMore } from "./list-states";

type SocialPagerProps = {
  list: PagedList<unknown>;
  /** Sayfalanan öğe sayısı; 0 ise sayfalama çizilmez. */
  count: number;
  page: number;
  pageCount: number;
  onChange: (page: number) => void;
  /** Listenin kalanı yüklenemediğinde gösterilen yeniden deneme düğmesinin metni. */
  retryLabel: string;
};

/** Liste altı: sayfa numaraları; kalan öğeler yüklenemediyse yeniden deneme. */
export function SocialPager({ list, count, page, pageCount, onChange, retryLabel }: Readonly<SocialPagerProps>) {
  return (
    <>
      {list.loadMoreError ? (
        <LoadMore label={retryLabel} loading={list.loadingMore} failed onLoad={list.loadMore} />
      ) : null}
      {count > 0 ? <Pager page={page} pageCount={pageCount} onChange={onChange} /> : null}
    </>
  );
}
