import { useFormatter, useTranslations } from "next-intl";

type Facts = {
  startsAt: string;
  place: string;
  scopeName: string;
  capacity: number | null;
  goingCount: number;
  started: boolean;
  cancelled: boolean;
};

/** Когда, где и сколько мест. Время всегда казахстанское, часовой пояс задан в i18n/request.ts. */
export function EventFacts({ event }: { event: Facts }) {
  const t = useTranslations("events");
  const format = useFormatter();
  const { capacity, goingCount } = event;
  return (
    <>
      {event.cancelled && <p className="font-bold text-danger">{t("cancelled")}</p>}
      <p className="font-medium">
        <time dateTime={event.startsAt}>
          {t("when", {
            date: format.dateTime(new Date(event.startsAt), {
              weekday: "long",
              day: "numeric",
              month: "long",
              year: "numeric",
            }),
            time: format.dateTime(new Date(event.startsAt), {
              hour: "2-digit",
              minute: "2-digit",
              hourCycle: "h23",
            }),
          })}
        </time>
      </p>
      <p>{event.place}</p>
      <p className="text-slate-600">{event.scopeName}</p>
      {!event.cancelled && (
        <p>
          {capacity === null
            ? t("going", { count: goingCount })
            : t("goingOf", { count: goingCount, capacity, free: Math.max(0, capacity - goingCount) })}
        </p>
      )}
    </>
  );
}
