import type { Metadata } from "next";
import "./globals.css";
import { Navbar } from "@/components/Navbar";

export const metadata: Metadata = {
  title: "Prowider — Lead Generation & Automatic Distribution System",
  description:
    "Concurrency-safe, fair round-robin lead distribution platform with PostgreSQL row locking, real-time SSE dashboard, and idempotent webhook processing.",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en">
      <body className="min-h-screen bg-slate-50 font-sans text-slate-900">
        <Navbar />
        <main className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
          {children}
        </main>
        <footer className="mt-12 border-t border-slate-200 bg-white">
          <div className="mx-auto flex max-w-7xl flex-col items-center justify-between gap-2 px-4 py-5 text-xs text-slate-500 sm:flex-row sm:px-6 lg:px-8">
            <span>Prowider — Lead Generation &amp; Automatic Distribution System</span>
            <span>Java 21 · Spring Boot 3 · PostgreSQL · Next.js</span>
          </div>
        </footer>
      </body>
    </html>
  );
}
