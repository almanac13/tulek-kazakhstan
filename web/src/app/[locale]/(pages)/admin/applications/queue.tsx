"use client";

import { useFormatter, useTranslations } from "next-intl";
import { useState } from "react";
import { Button, Field, FormError, text, useSubmit } from "@/components/form";
import { useRouter } from "@/i18n/navigation";
import { post, type Schemas } from "@/lib/api-client";

type Application = Schemas["ApplicationView"];

export function Queue({ items }: { items: Application[] }) {
  const t = useTranslations("queue");
  const router = useRouter();
  const [note, setNote] = useState("");

  function decided(result: Application) {
    setNote(
      result.status === "approved"
        ? t("approvedNote", { name: result.fullName, mezunId: result.mezunId ?? "" })
        : t("rejectedNote", { name: result.fullName }),
    );
    router.refresh();
  }

  return (
    <>
      <p role="status" className={note ? "border-l-4 border-brand pl-4 font-medium" : ""}>
        {note}
      </p>
      {items.length === 0 ? (
        <div>
          <p className="text-xl font-bold">{t("empty")}</p>
          <p className="mt-1 text-slate-700">{t("emptyBody")}</p>
        </div>
      ) : (
        <ul className="divide-y divide-slate-300 border-y border-slate-300">
          {items.map((item) => (
            <QueueItem key={item.id} item={item} onDecided={decided} />
          ))}
        </ul>
      )}
    </>
  );
}

function QueueItem({ item, onDecided }: { item: Application; onDecided: (result: Application) => void }) {
  const t = useTranslations();
  const format = useFormatter();
  const [rejecting, setRejecting] = useState(false);
  const { pending, error, run, onSubmit } = useSubmit();
  const place = { school: item.schoolName, year: String(item.graduationYear) };

  async function decide(body: Schemas["DecisionRequest"]) {
    onDecided(await post<Application>(`/admin/memberships/${item.id}/decision`, body));
  }

  return (
    <li className="space-y-3 py-5">
      <div>
        <h2 className="text-lg font-bold break-words">{item.fullName}</h2>
        <p>
          {item.className
            ? t("queue.detailsClass", { ...place, className: item.className })
            : t("queue.details", place)}
        </p>
        <p className="text-sm text-slate-600">
          {t("queue.submitted", {
            date: format.dateTime(new Date(item.submittedAt), { dateStyle: "medium", timeStyle: "short" }),
          })}
        </p>
      </div>
      <FormError code={error} />
      {rejecting ? (
        <form
          className="max-w-md space-y-3"
          onSubmit={onSubmit((data) => decide({ decision: "reject", reason: text(data, "reason") }))}
        >
          <Field label={t("fields.reason")} name="reason" required maxLength={500} autoComplete="off" autoFocus />
          <div className="flex flex-wrap gap-3">
            <Button type="submit" variant="danger" pending={pending}>
              {t("queue.rejectSubmit")}
            </Button>
            <Button variant="plain" onClick={() => setRejecting(false)}>
              {t("queue.cancel")}
            </Button>
          </div>
        </form>
      ) : (
        <div className="flex flex-wrap gap-3">
          <Button
            pending={pending}
            aria-label={`${t("queue.approve")}: ${item.fullName}`}
            onClick={() => run(() => decide({ decision: "approve", reason: null }))}
          >
            {t("queue.approve")}
          </Button>
          <Button
            variant="plain"
            aria-label={`${t("queue.reject")}: ${item.fullName}`}
            onClick={() => setRejecting(true)}
          >
            {t("queue.reject")}
          </Button>
        </div>
      )}
    </li>
  );
}
