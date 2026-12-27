import { Suspense } from "react";
import { notFound } from "next/navigation";
import { hasLocale, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import { WindowLoading } from "@/components/community";
import { ServerBoard } from "@/components/server-board";
import { getLiveServers } from "@/lib/server/servers";

export const metadata = { title: "XCore — Live servers" };

async function Servers({ lang }: { lang: Locale }) {
  return <ServerBoard lang={lang} initial={await getLiveServers().catch(() => null)} />;
}

export default async function Page({ params }: PageProps<"/[lang]/servers">) {
  const { lang } = await params;
  if (!hasLocale(lang)) notFound();
  return (
    <Suspense fallback={<WindowLoading
          label={communityCopy(lang).loading}
          title={ratingCopy(lang).serversTitle}
          description={ratingCopy(lang).serversAbout}
          tone="blue"
          shape="cards"
        />}>
      <Servers lang={lang} />
    </Suspense>
  );
}
