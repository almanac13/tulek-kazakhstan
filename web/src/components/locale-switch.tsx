import { useTranslations, type Locale } from "next-intl";
import { Link } from "@/i18n/navigation";

const names: Record<Locale, string> = { ru: "Русский", kk: "Қазақша" };

export function LocaleSwitch({ current }: { current: Locale }) {
  const t = useTranslations("nav");
  return (
    <nav aria-label={t("language")} className="flex gap-1">
      {(Object.keys(names) as Locale[]).map((locale) => (
        <Link
          key={locale}
          href="/"
          locale={locale}
          lang={locale}
          aria-current={locale === current ? "true" : undefined}
          className="rounded-md px-3 py-2 text-brand hover:underline aria-[current=true]:bg-brand aria-[current=true]:text-white"
        >
          {names[locale]}
        </Link>
      ))}
    </nav>
  );
}
