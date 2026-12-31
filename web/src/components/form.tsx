"use client";

import { useTranslations } from "next-intl";
import { useId, useState, type ComponentProps, type ReactNode, type SubmitEvent } from "react";
import { ApiError } from "@/lib/api-client";

/** Состояние отправки: блокирует повтор и хранит код ошибки. */
export function useSubmit() {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function run(action: () => Promise<void>) {
    if (pending) return;
    setPending(true);
    setError(null);
    try {
      await action();
    } catch (e) {
      setError(e instanceof ApiError ? e.code : "generic");
    } finally {
      setPending(false);
    }
  }

  return {
    pending,
    error,
    run,
    onSubmit: (action: (data: FormData) => Promise<void>) => (event: SubmitEvent<HTMLFormElement>) => {
      event.preventDefault();
      const data = new FormData(event.currentTarget);
      void run(() => action(data));
    },
  };
}

/**
 * Кнопка, вместо которой открывается форма или подтверждение. После закрытия фокус возвращается на
 * кнопку, иначе с клавиатуры место на странице теряется.
 */
export function useOpener() {
  const [state, setState] = useState<"initial" | "open" | "closed">("initial");
  return {
    isOpen: state === "open",
    open: () => setState("open"),
    close: () => setState("closed"),
    autoFocus: state === "closed",
  };
}

export function text(data: FormData, name: string): string {
  return String(data.get(name) ?? "").trim();
}

export function FormError({ code }: { code: string | null }) {
  const t = useTranslations("errors");
  if (!code) return null;
  const key = code as Parameters<typeof t>[0];
  return (
    <p role="alert" className="border-l-4 border-danger pl-3 font-medium text-danger">
      {t.has(key) ? t(key) : t("generic")}
    </p>
  );
}

const control =
  "mt-1 block min-h-11 w-full rounded-md border border-slate-500 bg-white px-3 py-2 text-base";

export function Field({ label, hint, ...input }: ComponentProps<"input"> & { label: string; hint?: string }) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="font-medium">
        {label}
      </label>
      <input id={id} aria-describedby={hint ? `${id}-hint` : undefined} className={control} {...input} />
      {hint && (
        <p id={`${id}-hint`} className="mt-1 text-sm text-slate-600">
          {hint}
        </p>
      )}
    </div>
  );
}

export function TextAreaField({ label, ...input }: ComponentProps<"textarea"> & { label: string }) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="font-medium">
        {label}
      </label>
      <textarea id={id} rows={4} className={control} {...input} />
    </div>
  );
}

export function SelectField({
  label,
  children,
  ...select
}: ComponentProps<"select"> & { label: string }) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="font-medium">
        {label}
      </label>
      <select id={id} className={control} {...select}>
        {children}
      </select>
    </div>
  );
}

export function Checkbox({ label, ...input }: ComponentProps<"input"> & { label: string }) {
  return (
    <label className="flex min-h-11 items-center gap-3">
      <input type="checkbox" className="size-5 shrink-0 accent-brand" {...input} />
      {label}
    </label>
  );
}

const variants = {
  primary: "bg-brand text-white hover:brightness-90",
  danger: "bg-danger text-white hover:brightness-90",
  plain: "border border-brand text-brand hover:bg-slate-50",
};

export function Button({
  pending = false,
  variant = "primary",
  children,
  ...button
}: ComponentProps<"button"> & { pending?: boolean; variant?: keyof typeof variants; children: ReactNode }) {
  const t = useTranslations("common");
  return (
    <button
      type="button"
      aria-disabled={pending}
      className={`min-h-11 rounded-md px-5 py-2 font-medium ${variants[variant]}`}
      {...button}
    >
      {pending ? t("sending") : children}
    </button>
  );
}
