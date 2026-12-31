import type { Metadata } from "next";
import { hasLocale, NextIntlClientProvider } from "next-intl";
import { getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import { Suspense, type ReactNode } from "react";
import { LocaleSwitch } from "@/components/locale-switch";
import { MainNav } from "@/components/main-nav";
import { Link } from "@/i18n/navigation";
import { routing } from "@/i18n/routing";
import "../globals.css";

type Props = { children: ReactNode; params: Promise<{ locale: string }> };

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("meta");
  // title ставит PageTitle: у каждой страницы свой.
  return { description: t("description") };
}

export default async function LocaleLayout({ children, params }: Props) {
  const { locale } = await params;
  if (!hasLocale(routing.locales, locale)) notFound();
  const t = await getTranslations("meta");

  return (
    <html lang={locale}>
      <body className="min-h-dvh bg-white font-sans text-slate-900 antialiased">
        <NextIntlClientProvider>
          <a
            href="#content"
            className="sr-only focus:not-sr-only focus:absolute focus:top-3 focus:left-3 focus:z-10 focus:rounded-md focus:bg-brand focus:px-5 focus:py-3 focus:font-medium focus:text-white"
          >
            {t("skip")}
          </a>
          <header className="border-b-4 border-sun">
            <div className="mx-auto flex max-w-3xl flex-wrap items-center justify-between gap-3 px-4 py-3">
              <Link href="/" className="py-2 text-lg font-bold text-brand">
                {t("title")}
              </Link>
              <LocaleSwitch current={locale} />
              <Suspense>
                <MainNav />
              </Suspense>
            </div>
          </header>
          <main id="content" tabIndex={-1} className="mx-auto max-w-3xl px-4 py-10">{children}</main>
        </NextIntlClientProvider>
      </body>
    </html>
  );
}
