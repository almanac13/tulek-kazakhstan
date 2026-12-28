"use client";

import { useTranslations } from "next-intl";
import { useId } from "react";
import { Button, FormError, useSubmit } from "@/components/form";
import { Photo } from "@/components/photo";
import { useRouter } from "@/i18n/navigation";
import { ApiError, send } from "@/lib/api-client";

const MAX_BYTES = 5 * 1024 * 1024;

export function PhotoForm({ photoId, name }: { photoId: string | null; name: string }) {
  const t = useTranslations("profile");
  const router = useRouter();
  const id = useId();
  const { pending, error, run } = useSubmit();

  async function upload(file: File) {
    if (file.size > MAX_BYTES) throw new ApiError("photo_too_large");
    const body = new FormData();
    body.set("file", file);
    await send("PUT", "/me/photo", body);
    router.refresh();
  }

  return (
    <section className="space-y-3">
      <h2 className="text-xl font-bold">{t("photo")}</h2>
      <div className="flex flex-wrap items-center gap-5">
        <Photo src={photoId && `/api/v1/me/photo?v=${photoId}`} name={name} large />
        <div className="min-w-0 space-y-3">
          <label htmlFor={id} className="font-medium">
            {t("photoFile")}
          </label>
          <input
            id={id}
            type="file"
            accept="image/jpeg,image/png,image/webp"
            aria-describedby={`${id}-hint`}
            className="mt-1 block w-full file:mr-3 file:min-h-11 file:cursor-pointer file:rounded-md file:border file:border-solid file:border-brand file:bg-white file:px-5 file:font-medium file:text-brand"
            onChange={(event) => {
              const input = event.currentTarget;
              const file = input.files?.[0];
              if (!file) return;
              void run(() => upload(file)).then(() => {
                input.value = "";
              });
            }}
          />
          <p id={`${id}-hint`} className="text-sm text-slate-600">
            {t("photoHint")}
          </p>
          <p role="status">{pending && t("photoSaving")}</p>
          {photoId && (
            <Button
              variant="plain"
              onClick={() =>
                run(async () => {
                  await send("DELETE", "/me/photo");
                  router.refresh();
                })
              }
            >
              {t("photoRemove")}
            </Button>
          )}
        </div>
      </div>
      <FormError code={error} />
    </section>
  );
}
