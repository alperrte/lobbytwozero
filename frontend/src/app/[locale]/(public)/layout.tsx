import type { ReactNode } from "react";
import { SessionProvider } from "@/features/auth";
import { MessagesNavBadge } from "@/features/messaging";
import { AppShell } from "@/shared/components/layout/app-shell";
import { Footer } from "@/shared/components/layout/footer";

export default function PublicLayout({
  children
}: Readonly<{ children: ReactNode }>) {
  return (
    <SessionProvider>
      <AppShell footer={<Footer />} navBadges={{ messages: <MessagesNavBadge /> }}>
        {children}
      </AppShell>
    </SessionProvider>
  );
}
