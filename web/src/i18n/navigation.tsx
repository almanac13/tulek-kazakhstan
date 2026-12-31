import { createNavigation } from "next-intl/navigation";
import type { ComponentProps } from "react";
import { routing } from "./routing";

const { Link: LocalizedLink, redirect, useRouter } = createNavigation(routing);

/**
 * Без предзагрузки: все страницы собираются для каждого человека заново, и ссылки меню добавляли
 * к каждому открытию около двадцати запросов к серверу.
 */
export function Link(props: ComponentProps<typeof LocalizedLink>) {
  return <LocalizedLink prefetch={false} {...props} />;
}

export { redirect, useRouter };
