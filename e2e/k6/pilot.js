// 200 человек одновременно пользуются платформой. Цель: p95 меньше 500 мс.
// Только для локального запуска и staging. Сначала добавьте людей из seed.sql, см. docs/pilot-check.md.
import encoding from "k6/encoding";
import http from "k6/http";
import { check, sleep } from "k6";

const base = __ENV.BASE_URL || "https://localhost";
const users = Number(__ENV.USERS || 200);
const hold = __ENV.HOLD || "2m";

export const options = {
  scenarios: {
    pilot: {
      executor: "ramping-vus",
      stages: [
        { duration: "30s", target: users },
        { duration: hold, target: users },
        { duration: "5s", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_duration: ["p(95)<500"],
    "http_req_duration{kind:page}": ["p(95)<500"],
    "http_req_duration{kind:api}": ["p(95)<500"],
    "http_req_duration{kind:login}": ["p(95)<500"],
    http_req_failed: ["rate<0.01"],
    checks: ["rate>0.99"],
  },
  // У каждого человека одна сессия на весь прогон.
  noCookiesReset: true,
  insecureSkipTLSVerify: __ENV.INSECURE === "1",
};

const headers = __ENV.STAGING_AUTH
  ? { Authorization: `Basic ${encoding.b64encode(__ENV.STAGING_AUTH)}` }
  : {};

function csrf() {
  const jar = http.cookieJar();
  if (!jar.cookiesForURL(base)["XSRF-TOKEN"]) {
    http.get(`${base}/api/v1/auth/csrf`, { headers, tags: { kind: "api", name: "csrf" } });
  }
  return jar.cookiesForURL(base)["XSRF-TOKEN"][0];
}

function change(method, path, body, kind, name) {
  return http.request(method, `${base}/api/v1${path}`, JSON.stringify(body), {
    headers: { ...headers, "Content-Type": "application/json", "X-XSRF-TOKEN": csrf() },
    tags: { kind, name },
  });
}

function api(path, name) {
  const response = http.get(`${base}/api/v1${path}`, { headers, tags: { kind: "api", name } });
  check(response, { "api отвечает 200": (r) => r.status === 200 });
  return response;
}

function page(path, name) {
  const response = http.get(`${base}/ru${path}`, { headers, tags: { kind: "page", name } });
  // Без входа web переадресует на /login, это не должно сойти за успех.
  check(response, { "страница открылась": (r) => r.status === 200 && !r.url.includes("/login") });
}

const read = () => sleep(2 + Math.random() * 4);

let me;

export default function () {
  if (!me) {
    const email = `load-${__VU}@mezun.example`;
    const login = change("POST", "/auth/login", { email, password: __ENV.PASSWORD }, "login", "login");
    if (!check(login, { "вход выполнен": (r) => r.status === 204 })) {
      sleep(5);
      return;
    }
    me = api("/me", "me").json();
  }
  const school = me.memberships[0].schoolId;

  page("/news", "news");
  read();
  const news = api("/news?size=20", "api news").json("items");
  page(`/news/${news[Math.floor(Math.random() * news.length)].id}`, "article");
  read();
  page(`/alumni?q=${encodeURIComponent(`Тестовая ${__VU}`)}`, "alumni search");
  read();
  const alumni = api(`/schools/${school}/alumni?page=${Math.floor(Math.random() * 20)}`, "api alumni").json("items");
  page(`/alumni/${alumni[0].userId}`, "alumnus");
  read();
  page("/events", "events");
  const events = api("/events", "api events").json("items");
  const event = events[Math.floor(Math.random() * events.length)];
  const rsvp = change("PUT", `/events/${event.id}/rsvp`, { going: Math.random() < 0.7 }, "api", "rsvp");
  check(rsvp, { "отметка сохранена": (r) => r.status === 200 });
  read();
  page("/achievements", "achievements");
  read();
  page("/fund", "fund");
  read();
}
