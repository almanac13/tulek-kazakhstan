import { getTranslations } from "next-intl/server";
import { ButtonLink, PageTitle } from "@/components/page";
import { apiGet, requireMe } from "@/lib/api-server";
import type { components } from "@/lib/api-types";
import { DeleteAccount } from "./delete-account";
import { PhotoForm } from "./photo-form";
import { ProfileForm } from "./profile-form";

export default async function ProfilePage() {
  const [me, t] = await Promise.all([requireMe(), getTranslations("profile")]);
  const profile = await apiGet<components["schemas"]["MyProfile"]>("/me/profile");
  const approved = me.memberships.some((membership) => membership.status === "approved");
  return (
    <div className="space-y-10">
      <div className="space-y-4">
        <PageTitle>{t("heading")}</PageTitle>
        {approved && (
          <ButtonLink href={`/alumni/${me.id}`} plain>
            {t("preview")}
          </ButtonLink>
        )}
      </div>
      <PhotoForm photoId={profile.photoId} name={profile.fullName} />
      <ProfileForm profile={profile} email={me.email} />
      <section className="max-w-prose space-y-3">
        <h2 className="text-xl font-bold">{t("exportHeading")}</h2>
        <p>{t("exportBody")}</p>
        <a
          href="/api/v1/me/export"
          download="mezun-my-data.json"
          className="inline-flex min-h-11 items-center rounded-md border border-brand px-5 py-2 font-medium text-brand hover:bg-slate-50"
        >
          {t("export")}
        </a>
      </section>
      <DeleteAccount />
    </div>
  );
}
