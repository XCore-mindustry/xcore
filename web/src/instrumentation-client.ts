import { beforeSend } from "./lib/visits";

// Runs before hydration, so it is in place before the root layout loads Umami.
Object.assign(window, { xcoreBeforeSend: beforeSend });
