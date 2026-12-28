import type { components } from "./api-types";

export type Industry = NonNullable<components["schemas"]["MyProfile"]["industry"]>;

export const INDUSTRIES = [
  "it",
  "engineering",
  "medicine",
  "education",
  "science",
  "finance",
  "law",
  "business",
  "government",
  "arts",
  "other",
] as const satisfies readonly Industry[];
