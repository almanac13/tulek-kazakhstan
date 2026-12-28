"use client";

import { useTranslations } from "next-intl";
import { useRouter } from "@/i18n/navigation";
import { post } from "@/lib/api-client";
import { useSubmit } from "./form";

export function LogoutButton() {
  const t = useTranslations("nav");
  const router = useRouter();
  const { run } = useSubmit();
  return (
    <button
      type="button"
      className="py-2 text-brand hover:underline"
      onClick={() =>
        run(async () => {
          await post("/auth/logout");
          router.push("/login");
          router.refresh();
        })
      }
    >
      {t("logout")}
    </button>
  );
}
