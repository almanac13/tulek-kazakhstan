import { useTranslations } from "next-intl";
import type { ReactNode } from "react";
import { Link } from "@/i18n/navigation";

/** Заголовок страницы и вкладки. React сам переносит title в head. */
export function PageTitle({ children }: { children: string }) {
  const t = useTranslations("meta");
  return (
    <>
      <title>{`${children} · ${t("title")}`}</title>
      <h1 className="text-3xl font-bold text-balance">{children}</h1>
    </>
  );
}

/** Итог действия вместо формы. */
export function Done({ heading, children }: { heading: string; children: ReactNode }) {
  return (
    <div role="status" className="max-w-md space-y-4">
      <PageTitle>{heading}</PageTitle>
      {children}
    </div>
  );
}

export function TextLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <Link href={href} className="inline-block py-2 text-brand underline">
      {children}
    </Link>
  );
}

export function ButtonLink({ href, children, plain = false }: { href: string; children: ReactNode; plain?: boolean }) {
  return (
    <Link
      href={href}
      className={`inline-flex min-h-11 items-center rounded-md px-5 py-2 font-medium ${
        plain ? "border border-brand text-brand hover:bg-slate-50" : "bg-brand text-white hover:brightness-90"
      }`}
    >
      {children}
    </Link>
  );
}
