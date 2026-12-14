import type { Metadata } from "next";
import type { ReactNode } from "react";
import { SessionProvider } from "@/features/auth";
import { MessagesDock, MessagesNavBadge } from "@/features/messaging";
import { NotificationProvider } from "@/features/notification";
import { AppShell } from "@/shared/components/layout/app-shell";
import { Footer } from "@/shared/components/layout/footer";

// Kişisel / giriş gerektiren alan: arama motorlarına kapalı.
export const metadata: Metadata = {
  robots: { index: false, follow: false }
};

/**
 * Oturum katmanı ve ortak uygulama kabuğu bu grupta tek kez kurulur (`(public)` ile aynı). Bölüm layout'ları ve sayfalar
 * `AppShell` / `PageContainer` kurmaz; genişlik ve hiza kabuktan gelir (frontend/frontend-layout.md). Grup değişince
 * (ör. giriş sayfasından buraya) katman yeniden kurulup oturum tazelenir; grup içi gezinmede korunur.
 */
export default function PrivateGroupLayout({
  children
}: Readonly<{ children: ReactNode }>) {
  return (
    <SessionProvider>
      <NotificationProvider>
        <AppShell footer={<Footer />} navBadges={{ messages: <MessagesNavBadge /> }}>
          {children}
        </AppShell>
      </NotificationProvider>
      <MessagesDock />
    </SessionProvider>
  );
}
