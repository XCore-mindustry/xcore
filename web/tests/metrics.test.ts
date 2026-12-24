import { describe, expect, test } from "bun:test";
import { HANDLERS, metrics, pageOf, PAGES, routeOf } from "../src/lib/server/metrics";

const app = `${import.meta.dir}/../src/app`;
const files = (pattern: string) => [...new Bun.Glob(pattern).scanSync(app)];

describe("route labels", () => {
  test("every page and route handler of the app has its own label", () => {
    const pages = files("[[]lang[]]/**/page.tsx").map((file) =>
      pageOf(`/${file.replace("[lang]", "en").replace("(community)/", "").replace(/\/page\.tsx$/, "")}`));
    expect(pages.toSorted()).toEqual(PAGES.filter((page) => page !== "other").toSorted());
    const handlers = files("**/route.ts").map((file) => `/${file.replace(/\/route\.ts$/, "")}`);
    expect(handlers.toSorted()).toEqual([...HANDLERS].toSorted());
  });

  test("addresses that are not pages share one label", () => {
    for (const path of ["", "/", "/wp-admin", "/en/wp-admin", "/en/player", "/en/home", "/en/top/1", "/en/players/1/2"])
      expect(pageOf(path)).toBe("other");
    expect(pageOf("/uk/")).toBe("home");
  });

  test("assets and prefetches are kept apart from page loads", () => {
    expect(routeOf("/_next/static/a.js", {})).toBe("static");
    expect(routeOf("/sprites/glyphs.webp?v=1", {})).toBe("static");
    expect(routeOf("/en/top?_rsc=1", { "next-router-prefetch": "1" })).toBe("prefetch");
    expect(routeOf("/en/top?_rsc=1", {})).toBe("top");
    expect(routeOf("/api/players?q=a", {})).toBe("/api/players");
  });
});

test("the Grafana dashboard shows every website metric", async () => {
  const dashboard = await Bun.file(
    `${import.meta.dir}/../../services/metrics-gateway/ops/grafana/dashboards/xcore-website.json`,
  ).text();
  const names = metrics.registry.getMetricsAsArray().map(({ name }) => name).filter((name) => name.startsWith("xcore_web_"));
  expect(names.length).toBeGreaterThan(0);
  for (const name of names) expect(dashboard).toContain(name);
});
