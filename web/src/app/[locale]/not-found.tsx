import { useTranslations } from "next-intl";
import { Link } from "@/i18n/navigation";

export default function NotFound() {
  const t = useTranslations("notFound");
  return (
    <>
      <h1 className="text-3xl font-bold">{t("heading")}</h1>
      <Link href="/" className="mt-6 inline-block py-2 text-brand underline">
        {t("home")}
      </Link>
    </>
  );
}
