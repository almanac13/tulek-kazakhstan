import type { components } from "./api-types";

type Schemas = components["schemas"];
type Category = Schemas["AchievementView"]["category"];
type Reason = Schemas["CreateReportRequest"]["reason"];
type Action = Schemas["JournalEntry"]["action"];

/** Record не даёт забыть значение, которое добавили в api. */
const keys = <Key extends string>(all: Record<Key, true>) => Object.keys(all) as Key[];

export const ACHIEVEMENT_CATEGORIES = keys<Category>({
  study: true,
  science: true,
  sport: true,
  arts: true,
  career: true,
  social: true,
  other: true,
});

export const REPORT_REASONS = keys<Reason>({
  spam: true,
  offensive: true,
  false_info: true,
  privacy: true,
  other: true,
});

export const JOURNAL_ACTIONS = keys<Action>({
  APPLICATION_APPROVED: true,
  APPLICATION_REJECTED: true,
  USER_BLOCKED: true,
  USER_UNBLOCKED: true,
  REPORT_ACCEPTED: true,
  REPORT_DISMISSED: true,
  ACHIEVEMENT_HIDDEN: true,
  ACHIEVEMENT_RESTORED: true,
  ROLE_GRANTED: true,
  ROLE_REVOKED: true,
  INVITATION_SENT: true,
  INVITATION_CANCELLED: true,
  ACCESS_CODE_ROTATED: true,
  NAME_CHANGED: true,
  NEWS_CREATED: true,
  NEWS_UPDATED: true,
  EVENT_CREATED: true,
  EVENT_UPDATED: true,
  EVENT_CANCELLED: true,
  CAMPAIGN_CREATED: true,
  CAMPAIGN_UPDATED: true,
});
