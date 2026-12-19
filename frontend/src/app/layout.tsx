import type { Metadata } from "next";
import { AuthProvider } from "@/features/auth/auth-context";
import { WorkspaceProvider } from "@/features/workspace/mock-store";
import "./globals.css";

export const metadata: Metadata = {
  title: "JobPilot AI",
  description:
    "AI-powered multi-source job aggregation and career recommendation platform.",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" className="dark">
      <body className="min-h-screen bg-[#050914] text-slate-100 antialiased">
        <AuthProvider>
          <WorkspaceProvider>{children}</WorkspaceProvider>
        </AuthProvider>
      </body>
    </html>
  );
}
