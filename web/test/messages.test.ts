import assert from "node:assert/strict";
import { test } from "node:test";
import kk from "../messages/kk.json" with { type: "json" };
import ru from "../messages/ru.json" with { type: "json" };

function flatten(value: object, prefix = ""): [string, unknown][] {
  return Object.entries(value).flatMap(([key, child]) =>
    typeof child === "object" && child !== null
      ? flatten(child, `${prefix}${key}.`)
      : [[`${prefix}${key}`, child] as [string, unknown]],
  );
}

test("ru и kk содержат одинаковые ключи", () => {
  const keys = (messages: object) => flatten(messages).map(([key]) => key).sort();
  assert.deepEqual(keys(kk), keys(ru));
});

test("пустых переводов нет", () => {
  for (const [key, text] of [...flatten(ru), ...flatten(kk)]) {
    assert.ok(typeof text === "string" && text.trim() !== "", key);
  }
});
