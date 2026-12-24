import { expect, test } from "bun:test";
import { beforeSend } from "../src/lib/visits";

const site = "https://x-core.org";

test("link codes, operations and searches are hidden, other parameters stay", () => {
  expect(beforeSend("event", { url: `${site}/en/link?code=ABC234&utm_source=discord`, referrer: "/en/me?operation=1-2" }))
    .toEqual({ url: `${site}/en/link?code=***&utm_source=discord`, referrer: "/en/me?operation=***" });
  expect(beforeSend("performance", { url: `${site}/en/link?a=1&code=ABC234#x` })?.url).toBe(`${site}/en/link?a=1&code=***#x`);
  expect(beforeSend("event", { url: `${site}/en/top?ladder=hexed` })?.url).toBe(`${site}/en/top?ladder=hexed`);
});

test("a parameter with an encoded name is hidden too", () => {
  expect(beforeSend("performance", { url: `${site}/en/link?%63ode=ABC234&%zz=1`, referrer: "/en/me?oper%61tion=1&%71=osp" }))
    .toEqual({ url: `${site}/en/link?code=***&%zz=1`, referrer: "/en/me?operation=***&q=***" });
});

test("typing a search is one page view, and a later visit to the same page counts again", () => {
  const send = (url: string) => beforeSend("event", { url: site + url });
  expect(send("/en/players?q=a")).not.toBeNull();
  expect(send("/en/players?q=ab")).toBeNull();
  expect(send("/en/players/7")).not.toBeNull();
  expect(send("/en/players?q=ab")).not.toBeNull();
});
