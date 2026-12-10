import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Route, Routes } from 'react-router'
import { Toaster } from 'sonner'
import { AppShell } from '@/components/app-shell'
import { ApplicationPage } from '@/pages/application-page'
import { ApplyPage } from '@/pages/apply-page'
import { BodyPage } from '@/pages/body-page'
import { DirectorPage } from '@/pages/director-page'
import { VerifyPage } from '@/pages/verify-page'
import { EligibilityPage } from '@/pages/eligibility-page'
import { MinePage } from '@/pages/mine-page'
import { QueuePage } from '@/pages/queue-page'
import { RulesPage } from '@/pages/rules-page'
import { HelpPage } from '@/pages/help-page'
import { EnforcementCasePage, EnforcementListPage, StopOrderStatusPage } from '@/pages/enforcement-pages'
import { InspectorAgendaPage, VisitPage } from '@/pages/inspector-pages'
import { StartPage } from '@/pages/start-page'
import { DashboardPage } from '@/pages/dashboard-page'
import { LandingPage } from '@/pages/landing-page'
import { DisclaimerPage } from '@/pages/disclaimer-page'
import { PrivacyPage } from '@/pages/privacy-page'
import { AuditPage, HolidaysPage, SettingsPage, StatusPage, UsersPage } from '@/pages/system-pages'
import { PublicLayout } from '@/components/public-layout'
import { NotificationsPage } from '@/pages/notifications-page'

const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: 1, refetchOnWindowFocus: true, staleTime: 15_000 } },
})

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <Routes>
          {/* Public landing page (ADR 0029): its own layout; the sidebar layout starts with the services */}
          <Route index element={<LandingPage />} />
          {/* Pages anyone may open (ADR 0029): always the public frame; its header leads back to the workspace */}
          <Route element={<PublicLayout />}>
            <Route path="check" element={<EligibilityPage />} />
            <Route path="verify" element={<VerifyPage />} />
            <Route path="help" element={<HelpPage />} />
            <Route path="help/:role" element={<HelpPage />} />
            <Route path="stop-orders/:reference" element={<StopOrderStatusPage />} />
            <Route path="verify/:number" element={<VerifyPage />} />
            <Route path="disclaimer" element={<DisclaimerPage />} />
            <Route path="privacy" element={<PrivacyPage />} />
          </Route>
          <Route element={<AppShell />}>
            <Route path="system/settings" element={<SettingsPage />} />
            <Route path="start" element={<StartPage />} />
            <Route path="dashboard" element={<DashboardPage />} />
            <Route path="system/users" element={<UsersPage />} />
            <Route path="system/holidays" element={<HolidaysPage />} />
            <Route path="system/audit" element={<AuditPage />} />
            <Route path="system/status" element={<StatusPage />} />
            <Route path="apply" element={<ApplyPage />} />
            <Route path="applications" element={<MinePage />} />
            <Route path="applications/:id" element={<ApplicationPage />} />
            <Route path="officer" element={<QueuePage />} />
            <Route path="body" element={<BodyPage />} />
            <Route path="director" element={<DirectorPage />} />
            <Route path="admin/rules" element={<RulesPage />} />
            <Route path="notifications" element={<NotificationsPage />} />
            <Route path="inspector" element={<InspectorAgendaPage />} />
            <Route path="inspector/visit" element={<VisitPage />} />
            <Route path="enforcement" element={<EnforcementListPage />} />
            <Route path="enforcement/:id" element={<EnforcementCasePage />} />
            <Route path="director/applications/:id" element={<ApplicationPage director />} />
            <Route path="officer/applications/:id" element={<ApplicationPage officer />} />
          </Route>
        </Routes>
      </BrowserRouter>
      <Toaster richColors position="top-center" />
    </QueryClientProvider>
  )
}
