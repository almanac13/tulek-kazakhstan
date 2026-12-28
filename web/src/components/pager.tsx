import { useTranslations } from "next-intl";
import { ButtonLink } from "./page";

export const PAGE_SIZE = 20;

/** Номер страницы из адреса, неверный превращается в 0. */
export function pageNumber(value: string | string[] | undefined): number {
  const page = Number(value ?? 0);
  return Number.isInteger(page) && page >= 0 && page <= 10_000 ? page : 0;
}

export function Pager({ page, total, href }: { page: number; total: number; href: (page: number) => string }) {
  const t = useTranslations("pager");
  const hasNext = (page + 1) * PAGE_SIZE < total;
  if (page === 0 && !hasNext) return null;
  return (
    <nav aria-label={t("pages")} className="flex gap-3">
      {page > 0 && (
        <ButtonLink plain href={href(page - 1)}>
          {t("previous")}
        </ButtonLink>
      )}
      {hasNext && (
        <ButtonLink plain href={href(page + 1)}>
          {t("next")}
        </ButtonLink>
      )}
    </nav>
  );
}
