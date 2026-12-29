import "server-only";
import { apiGet, isAdmin, type Me } from "./api-server";
import type { components } from "./api-types";

export type School = { id: string; name: string; managed: boolean };

/** Лицеи, выпускников которых видит человек: сначала свой, потом те, которыми он управляет. */
export async function visibleSchools(me: Me): Promise<School[]> {
  const managed = await managedSchools(me);
  const isManaged = (id: string) => managed.some((school) => school.id === id);
  const own = me.memberships
    .filter((membership) => membership.status === "approved")
    .map(({ schoolId, schoolName }) => ({ id: schoolId, name: schoolName, managed: isManaged(schoolId) }));
  return [
    ...own,
    ...managed
      .filter((school) => own.every((other) => other.id !== school.id))
      .map(({ id, name }) => ({ id, name, managed: true })),
  ];
}

export async function managedSchools(me: Me) {
  return isAdmin(me) ? apiGet<components["schemas"]["ManagedSchool"][]>("/admin/schools") : [];
}
