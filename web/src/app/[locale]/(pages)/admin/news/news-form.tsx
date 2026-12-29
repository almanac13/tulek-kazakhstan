"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Checkbox, Field, FormError, text, TextAreaField, useSubmit } from "@/components/form";
import { ScopeSelect } from "@/components/scope-select";
import { useRouter } from "@/i18n/navigation";
import { post, send, type Schemas } from "@/lib/api-client";

export function NewsForm({
  news,
  scopes = [],
}: {
  news?: Schemas["ManagedNews"];
  scopes?: Schemas["ManagedScope"][];
}) {
  const t = useTranslations();
  const router = useRouter();
  const [saved, setSaved] = useState(false);
  const { pending, error, onSubmit } = useSubmit();

  return (
    <form
      className="max-w-prose space-y-5"
      onChange={() => setSaved(false)}
      onSubmit={onSubmit(async (data) => {
        const body: Schemas["UpdateNewsRequest"] = {
          title: text(data, "title"),
          body: text(data, "body"),
          published: data.has("published"),
        };
        if (news) {
          await send("PATCH", `/admin/news/${news.id}`, body);
          setSaved(true);
        } else {
          const create: Schemas["CreateNewsRequest"] = { ...body, scopeId: text(data, "scopeId") };
          await post("/admin/news", create);
          router.push("/admin/news");
        }
        router.refresh();
      })}
    >
      {!news && <ScopeSelect scopes={scopes} />}
      <Field label={t("fields.title")} name="title" required maxLength={200} defaultValue={news?.title} />
      <TextAreaField
        label={t("fields.body")}
        name="body"
        required
        rows={12}
        maxLength={10_000}
        defaultValue={news?.body}
      />
      <Checkbox
        label={t("manageNews.publish")}
        name="published"
        defaultChecked={news?.status === "published"}
      />
      <FormError code={error} />
      <div className="flex flex-wrap items-center gap-4">
        <Button type="submit" pending={pending}>
          {t("common.save")}
        </Button>
        <p role="status" className="font-medium text-brand">
          {saved && t("common.saved")}
        </p>
      </div>
    </form>
  );
}
