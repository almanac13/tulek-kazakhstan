import { notFound } from "next/navigation";

/** Неизвестный адрес внутри языка показывает переведённую страницу 404. */
export default function CatchAll() {
  notFound();
}
