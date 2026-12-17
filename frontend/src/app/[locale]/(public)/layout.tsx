import type { ReactNode } from "react";
import { SessionProvider } from "@/features/auth";
import { NotificationProvider } from "@/features/notification";
import { AppShell } from "@/shared/components/layout/app-shell";
import { Footer } from "@/shared/components/layout/footer";

export default function PublicLayout({
  children
}: Readonly<{ children: ReactNode }>) {
  return (
    <SessionProvider>
      <NotificationProvider>
        <AppShell footer={<Footer />}>{children}</AppShell>
      </NotificationProvider>
    </SessionProvider>
  );
}
