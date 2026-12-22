import { lang } from "next/root-params";
import { WindowLoading } from "@/components/community";
import { hasLocale, locales } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";

/** Shown the moment a match is clicked: which match it is, only the address knows. */
export default async function Loading() {
  const locale = await lang();
  return <WindowLoading label={communityCopy(hasLocale(locale) ? locale : locales[0]).loading} tone="orange" shape="table" />;
}
