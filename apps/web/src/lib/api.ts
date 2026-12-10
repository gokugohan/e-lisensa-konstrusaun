/** Typed client for the e-Lisensa API (services/api). Shapes mirror ApplicationDtos and ClockState. */

export type Owner = 'ADMINISTRATION' | 'APPLICANT' | 'EXTERNAL_BODY'
export type ClockState = {
  kind: string
  article: string
  owner: Owner
  limit: number
  unit: 'WORKING_DAYS' | 'MONTHS'
  used: number
  left: number
  due: string
  paused: boolean
  overdue: boolean
  ratio: number
}
export type Status =
  | 'DRAFT' | 'SUBMITTED' | 'WAITING_APPLICANT' | 'CONSULTATIONS' | 'PRELIM_APPROVED' | 'TECH_REVIEW'
  | 'LICENCE_APPROVED' | 'LICENCE_ISSUED' | 'WORKS' | 'INSPECTION_REQUESTED' | 'INSPECTION_APPROVED' | 'COMPLETED'
  | 'REFUSED' | 'LAPSED' | 'ARCHIVED' | 'EMBARGOED'

export type EligibilityRequest = {
  workType: string
  riskZone: boolean
  publicEntity: boolean
  urban: boolean
  traditionalSingleFamily: boolean
  costUsd: number
  externalInfra: boolean
  floors: number
  envRisk: boolean
  areaM2: number
}
export type Outcome = 'EXEMPT' | 'PUBLIC_OPINION' | 'SIMPLIFIED' | 'FULL' | 'NOT_ALLOWED'
export type EligibilityResult = { outcome: Outcome; reasonKey: string; checks: { key: string; ok: boolean }[] }

export type CreateApplication = {
  applicantName: string
  applicantIdNumber: string
  parcelCadastralId: string
  workType: string
  buildingUse: string
  floors: number
  grossAreaM2: number
  costUsd: number
  description?: string
  urban: boolean
  riskZone: boolean
  externalInfra: boolean
  envRisk: boolean
  /** False: the owner's authorisation is required (art. 10(2)). */
  ownerIsApplicant: boolean
  /** False: a cadastral survey declaration replaces the land title. */
  landTitled: boolean
  /** Art. 25: planned works period in months. */
  worksMonths?: number
}
export type TimelineEntry = { at: string; actor: string; eventKey: string; note?: string; article?: string }
export type ApplicationView = Omit<CreateApplication, 'urban' | 'riskZone' | 'externalInfra' | 'envRisk' | 'applicantIdNumber' | 'ownerIsApplicant' | 'landTitled'> & {
  id: string
  reference: string
  regime?: string
  status: Status
  createdOn: string
  submittedOn?: string
  clock?: ClockState
  /** The one extension of the technical-designs period (art. 16(1)), if asked for. */
  extension?: ExtensionView
  /** Set when the licence is issued (art. 26). */
  licenceNumber?: string
  licenceIssuedOn?: string
  /** Works, final inspection (arts. 25, 30, 38-39). */
  works?: WorksView
  /** Set when the use licence is issued (art. 43). */
  useLicenceNumber?: string
  useLicenceIssuedOn?: string
  /** Legal settings version of this case (ADR 0016); absent while a draft = the current settings. */
  rulesVersion?: number
  /** Q1: a simplified case that goes straight to the licence decision (consultations happen there). */
  directLicence?: boolean
  /** Law 1/2025 art. 4: the stop order holding these works, if any. */
  embargoReference?: string
  embargoedOn?: string
  timeline: TimelineEntry[]
}
/** Legal settings (ADR 0016); question numbers as in the document for MOP. */
export type RuleSet = {
  consultedBodies: string[]
  opinionsBeforeDecision: 'NONE_BLOCK' | 'ALL_REQUIRED' | 'UNFAVOURABLE_BINDS'
  bindingBodies: string[]
  extensionGrantedBy: 'TECHNICIAN' | 'DIRECTOR'
  extensionMaxMonths: number
  licenceClockFrom: 'TECHNICAL_DESIGNS' | 'APPLICATION'
  siteNoticeHolder: 'INITIALS' | 'FULL_NAME'
  defaultWorksMonths: number
  maxWorksMonths: number
  lapseDeclaredBy: 'TECHNICIAN' | 'DIRECTOR' | 'AUTOMATIC'
  inspectionCommittee: string
  simplifiedSkipsPrelim: boolean
  opinionSilence: 'FLAG' | 'FAVOURABLE' | 'WAIT'
  lateDesigns: 'FLAG' | 'LAPSE' | 'ARCHIVE'
  archiveNoticeDays: number
  worksExtensionGrantedBy: 'TECHNICIAN' | 'DIRECTOR'
  enforcementDecidedBy: 'HEAD_OF_SERVICE' | 'DIRECTOR'
  /** Question 16: Law 1/2025's day counts are working days (the law says "dias"). */
  enforcementWorkingDays: boolean
}
/** Enforcement (Law 1/2025) and fines (DL 9/2022 art. 46). */
export const OFFENCES = ['NO_LICENCE', 'NOT_AS_APPROVED', 'USE_WITHOUT_USE_LICENCE', 'NO_SITE_NOTICE_OR_LOGBOOK', 'FALSE_DECLARATION'] as const
export type Offence = (typeof OFFENCES)[number]
export type Measure = 'LEGALISE' | 'CORRECT' | 'DEMOLISH'
/** Law 1/2025 arts. 6(3), 9, 11, 12, 13(4). */
export type MeasureKind = 'SITE_SEALING' | 'COERCIVE_DEMOLITION' | 'EVICTION' | 'CESSATION_OF_USE' | 'TRANSITIONAL_STAY'
export type MeasureView = {
  id: string; kind: MeasureKind; orderedOn: string; effectiveOn: string; dueOn?: string; reasons: string
  options?: string; costsUsd?: number; costsDueOn?: string
}
export type FineView = {
  id: string; offence: Offence; company: boolean; minUsd: number; maxUsd: number; amountUsd: number
  offenderName: string; reasons: string; issuedOn: string; status: 'ISSUED' | 'PAID' | 'CONTESTED'; paidOn?: string
  paymentReference: string
}
export type EnforcementCaseView = {
  id: string; reference: string; parcelCadastralId: string; location: string; finding: Offence; description: string
  applicationReference?: string; status: 'STOP_ORDERED' | 'CONFIRMED' | 'NOT_CONFIRMED' | 'LAPSED' | 'DECIDED' | 'CLOSED'
  stopOrderOn: string; confirmDueOn: string; confirmedOn?: string; decisionDueOn?: string; decision?: Measure
  decisionNote?: string; decisionDeadline?: string; decidedOn?: string; legalisationReference?: string
  closedOn?: string; closedNote?: string; decidedBy: 'HEAD_OF_SERVICE' | 'DIRECTOR'; fines: FineView[]
  timeline: { at: string; actor: string; eventKey: string; note?: string; article?: string }[]
  notConfirmedNote?: string
  measures: MeasureView[]
  /** Auto de notícia (Law 1/2025 art. 5(1)-(2)). The names below are for staff only. */
  foundAt?: string; witnesses?: string; worksState?: string
  notifications: NoticeView[]
  appeals: AppealView[]
}
export const PARTIES = ['TECHNICAL_DIRECTOR', 'LICENCE_HOLDER', 'FOREMAN', 'WORKER', 'OWNER'] as const
export type Party = (typeof PARTIES)[number]
export const HOWS = ['IN_PERSON', 'POSTED_ON_SITE', 'REGISTERED_MAIL'] as const
export type How = (typeof HOWS)[number]
export type NoticeView = { id: string; party: Party; recipient: string; notifiedOn: string; how: How }
export const APPEAL_KINDS = ['COMPLAINT', 'HIERARCHICAL_APPEAL', 'COURT'] as const
export type AppealKind = (typeof APPEAL_KINDS)[number]
export const OUTCOMES = ['ACCEPTED', 'PARTLY_ACCEPTED', 'REJECTED'] as const
export type AppealOutcome = 'PENDING' | (typeof OUTCOMES)[number]
export type AppealView = { id: string; kind: AppealKind; against: string; filedOn: string; note?: string; outcome: AppealOutcome; decidedOn?: string; decisionNote?: string }
export type StopOrderStatus = Pick<EnforcementCaseView, 'reference' | 'status' | 'parcelCadastralId' | 'finding'
  | 'stopOrderOn' | 'confirmedOn' | 'decision' | 'decisionDeadline'> & {
  measures?: { kind: MeasureKind; effectiveOn: string; dueOn?: string }[]
}
/** A notice: translation key + parameters (case reference, clock kind, dates; never names). */
export type NotificationView = {
  id: string
  messageKey: string
  params: Record<string, string>
  applicationId?: string
  createdAt: string
  read: boolean
}
export type RulesVersion = { version: number; settings: RuleSet; note: string; changedAt: string; byMe: boolean }
export type InspectionView = {
  requestedOn: string
  scheduledFor?: string
  committee?: string
  result?: 'APPROVED' | 'CORRECTIONS'
  note?: string
  decidedOn?: string
}
export type WorksView = {
  worksMonths: number
  startedOn?: string
  stoppedOn?: string
  /** MOP may declare the licence lapsed now (art. 30); computed by the server. */
  lapseGround: boolean
  /** Art. 30: the one extension of the works period, if asked for. */
  extension?: ExtensionView
  inspection?: InspectionView
}
export type ExtensionView = {
  requestedOn: string
  reason: string
  decidedOn?: string
  granted?: boolean
  grantedMonths?: number
  note?: string
}
export type QueueItem = Pick<
  ApplicationView,
  'id' | 'reference' | 'applicantName' | 'parcelCadastralId' | 'workType' | 'buildingUse' | 'floors' | 'grossAreaM2' | 'status' | 'clock'
>

export const CONSULTATION_BODIES = ['ANLA', 'FIRE', 'EDTL', 'BTL', 'CIVIL_PROTECTION'] as const
export type ConsultationBody = (typeof CONSULTATION_BODIES)[number]
export type Opinion = 'FAVOURABLE' | 'CONDITIONAL' | 'UNFAVOURABLE'
export type ConsultationView = {
  id: string
  body: ConsultationBody
  sentOn: string
  answeredOn?: string
  result?: Opinion
  note?: string
  clock?: ClockState
  /** Favourable by silence (Q3, art. 15). */
  tacit?: boolean
}
/** What an external body sees: the works and the plot, never the applicant. */
export type BodyConsultationView = Pick<
  ApplicationView,
  'reference' | 'parcelCadastralId' | 'workType' | 'buildingUse' | 'floors' | 'grossAreaM2' | 'description'
> &
  ConsultationView

/** Fee notice frozen at approval (arts. 24, 29); amounts are strings or numbers from BigDecimal. */
export type FeeNotice = {
  paymentReference: string
  items: Record<string, number>
  totalUsd: number
  guaranteeUsd: number
  illustrative: boolean
  issuedOn: string
  declaredOn?: string
  confirmedOn?: string
  rejectedNote?: string
}
/** Public licence check (R11): initials only. */
export type PublicLicence = {
  licenceNumber: string
  state: string
  useLicenceNumber?: string
  useLicenceIssuedOn?: string
  /** SHA-256 of the archived PDFs, to check that a copy is the original. */
  licenceSha256?: string
  useLicenceSha256?: string
  holderInitials: string
  parcelCadastralId: string
  workType: string
  buildingUse: string
  issuedOn: string
}
export type DocumentKind = { kind: string; stage: 1 | 2 | 3 }
/** One required document of this application (DMN document-checklist, R8). */
export type ChecklistItem = { kind: string; stage: 1 | 2 | 3; uploaded: boolean }
export type DocumentView = {
  id: string
  kind: string
  stage: 1 | 2 | 3
  fileName: string
  contentType: string
  sizeBytes: number
  sha256: string
  uploadedOn: string
}

/** Error carrying the API's ProblemDetail; `detail` is a translation key such as err.notDraft. */
export class ApiError extends Error {
  readonly status: number
  readonly key: string
  /** Invalid request: field name -> translation key (val.required, val.format, ...). */
  readonly fields: Record<string, string>
  constructor(status: number, key: string, fields: Record<string, string> = {}) {
    super(key)
    this.status = status
    this.key = key
    this.fields = fields
  }
}

/** Spring sets XSRF-TOKEN; every state-changing call echoes it (double-submit cookie). */
function csrfHeader(method: string): Record<string, string> {
  if (method === 'GET') return {}
  const m = /(?:^|; )XSRF-TOKEN=([^;]*)/.exec(document.cookie)
  return m ? { 'X-XSRF-TOKEN': decodeURIComponent(m[1]) } : {}
}

async function call<T>(method: string, path: string, body?: unknown): Promise<T> {
  let res: Response
  try {
    res = await fetch(`/api${path}`, {
      method,
      credentials: 'same-origin',
      headers: { ...(body === undefined ? {} : { 'Content-Type': 'application/json' }), ...csrfHeader(method) },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, 'err.network')
  }
  if (!res.ok) {
    let key = res.status === 401 ? 'err.notAuthenticated' : res.status === 403 ? 'err.forbidden' : 'err.generic'
    let fields: Record<string, string> = {}
    try {
      const p = (await res.json()) as { detail?: string; fields?: Record<string, string> }
      if (p.detail && /^(err|val)\./.test(p.detail)) key = p.detail.startsWith('err.noSuchStep.') ? 'err.noSuchStep' : p.detail
      fields = p.fields ?? {}
    } catch { /* not JSON */ }
    throw new ApiError(res.status, key, fields)
  }
  return res.status === 204 ? (undefined as T) : ((await res.json()) as T)
}

export type Me = { displayName: string; roles: string[] }

/** Multipart upload: the browser sets the boundary header itself; the CSRF token is added as for any POST. */
async function uploadFile<T>(path: string, form: FormData, method: 'POST' | 'PUT' = 'POST'): Promise<T> {
  let res: Response
  try {
    res = await fetch(`/api${path}`, { method, credentials: 'same-origin', headers: csrfHeader(method), body: form })
  } catch {
    throw new ApiError(0, 'err.network')
  }
  if (!res.ok) {
    let key = res.status === 413 ? 'err.fileTooLarge' : res.status === 403 ? 'err.forbidden' : 'err.generic'
    try {
      const p = (await res.json()) as { detail?: string }
      if (p.detail && /^(err|val)\./.test(p.detail)) key = p.detail
    } catch { /* not JSON */ }
    throw new ApiError(res.status, key)
  }
  return (await res.json()) as T
}

/** Inspector app (ADR 0019; Sprint 10). No names on the agenda (rule 6). */
export type AgendaKind = 'INSPECTION' | 'WORKS' | 'ENFORCEMENT'
export type AgendaItem = {
  kind: AgendaKind
  applicationId?: string
  enforcementCaseId?: string
  reference: string
  parcelCadastralId: string
  what: string
  date?: string
}
export type CheckResult = 'OK' | 'NOT_OK' | 'NA'
export type VisitRequest = {
  applicationId?: string
  enforcementCaseId?: string
  parcelCadastralId?: string
  visitedAt: string
  latitude?: number
  longitude?: number
  accuracyM?: number
  checklist: Record<string, CheckResult>
  notes?: string
  /** Law 1/2025 art. 4: a stop order found on this visit. */
  stopOrder?: { location: string; finding: Offence; description: string }
}
export type PhotoView = { id: string; takenAt: string; latitude?: number; longitude?: number }
export type VisitView = {
  id: string
  applicationId?: string
  enforcementCaseId?: string
  enforcementReference?: string
  parcelCadastralId: string
  visitedAt: string
  receivedAt: string
  latitude?: number
  longitude?: number
  accuracyM?: number
  checklist: Record<string, CheckResult>
  notes?: string
  mine: boolean
  photos: PhotoView[]
}

/** System administration (ADR 0028). */
export type AdminUser = { id: string; username: string; firstName?: string; lastName?: string; email?: string; enabled: boolean; createdAt?: string; roles: string[] }
export type Created = { user: AdminUser; temporaryPassword: string }
export type AdminHoliday = { day: string; name: string; estimated: boolean; editable: boolean }
export type AuditRow = { source: 'CASE' | 'ENFORCEMENT' | 'SETTINGS' | 'ADMIN'; at: string; actor: string; eventKey: string; note?: string; article?: string; reference?: string }
export type AuditFilters = { source: string; from: string; to: string; q: string }
export type SysStatus = { version: string; serverTime: string; checks: { name: string; ok: boolean }[]; outboxPending?: number; failedJobs?: number; applications?: number; enforcementCases?: number }

/** Public figures for the landing-page map (ADR 0030): counts only. */
export type PublicStats = {
  asOf: string
  municipalities: { code: string; licences: number; inProgress: number; openStopOrders: number }[]
  licences: number; inProgress: number; openStopOrders: number
}

/** General settings shown to everyone (ADR 0031). */
export type Branding = { appName: string; orgLine?: string; supportEmail?: string; supportPhone?: string; customLogo: boolean; logoVersion: number }

export const api = {
  branding: () => call<Branding>('GET', '/public/branding'),
  sysUpdateBranding: (b: { appName: string; orgLine?: string; supportEmail?: string; supportPhone?: string }) => call<Branding>('PUT', '/system/branding', b),
  sysUploadLogo: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return uploadFile<Branding>('/system/branding/logo', form)
  },
  sysResetLogo: () => call<Branding>('POST', '/system/branding/logo/reset'),
  publicStats: () => call<PublicStats>('GET', '/public/stats'),
  sysUsers: (search: string, page: number, size: number) =>
    call<{ total: number; users: AdminUser[] }>('POST', '/system/users/search', { search, page, size }),
  sysCreateUser: (b: { username: string; firstName: string; lastName: string; email?: string; roles: string[] }) => call<Created>('POST', '/system/users', b),
  sysSetRoles: (id: string, roles: string[]) => call<AdminUser>('PUT', `/system/users/${id}/roles`, { roles }),
  sysSetEnabled: (id: string, enabled: boolean, reason?: string) => call<AdminUser>('PUT', `/system/users/${id}/enabled`, { enabled, reason }),
  sysResetPassword: (id: string) => call<Created>('POST', `/system/users/${id}/password`),
  sysHolidays: () => call<AdminHoliday[]>('GET', '/system/holidays'),
  sysAddHoliday: (b: { day: string; name: string; estimated: boolean; reason: string }) => call<AdminHoliday>('POST', '/system/holidays', b),
  sysConfirmHoliday: (day: string, reason: string) => call<AdminHoliday>('POST', `/system/holidays/${day}/confirm`, { reason }),
  sysRemoveHoliday: (day: string, reason: string) => call<void>('POST', `/system/holidays/${day}/remove`, { reason }),
  sysAudit: (f: AuditFilters, page: number, size: number) => call<{ total: number; rows: AuditRow[] }>('POST', '/system/audit/search', {
    source: f.source || undefined, from: f.from || undefined, to: f.to || undefined, q: f.q || undefined, page, size }),
  sysStatus: () => call<SysStatus>('GET', '/system/status'),
  agenda: () => call<AgendaItem[]>('GET', '/inspector/agenda'),
  visitChecklist: () => call<string[]>('GET', '/inspector/checklist'),
  /** PUT with the phone's id: sending twice stores once. */
  saveVisit: (id: string, r: VisitRequest) => call<VisitView>('PUT', `/inspector/visits/${id}`, r),
  saveVisitPhoto: (visitId: string, photoId: string, file: File, at?: { latitude: number; longitude: number }) => {
    const form = new FormData()
    form.append('file', file)
    form.append('takenAt', new Date(file.lastModified || Date.now()).toISOString())
    if (at) { form.append('latitude', String(at.latitude)); form.append('longitude', String(at.longitude)) }
    return uploadFile<PhotoView>(`/inspector/visits/${visitId}/photos/${photoId}`, form, 'PUT')
  },
  visitsForApplication: (id: string) => call<VisitView[]>('GET', `/inspector/visits?applicationId=${id}`),
  visitsForEnforcement: (id: string) => call<VisitView[]>('GET', `/inspector/visits?enforcementCaseId=${id}`),
  visitPhotoUrl: (photoId: string) => `/api/inspector/photos/${photoId}`,
  fees: (id: string) => call<FeeNotice>('GET', `/applications/${id}/fees`),
  declarePaid: (id: string) => call<FeeNotice>('POST', `/applications/${id}/fees/declare`),
  decidePayment: (id: string, confirm: boolean, note: string) =>
    call<FeeNotice>('POST', `/officer/applications/${id}/payment`, { confirm, note }),
  issueLicence: (id: string) => call<ApplicationView>('POST', `/officer/applications/${id}/issue`),
  licencePdfUrl: (id: string) => `/api/applications/${id}/licence.pdf`,
  siteNoticeUrl: (id: string) => `/api/applications/${id}/site-notice.pdf`,
  useLicenceUrl: (id: string) => `/api/applications/${id}/use-licence.pdf`,
  // Works, inspection, use licence, lapse (arts. 25, 30, 38-39, 43)
  startWorks: (id: string) => call<ApplicationView>('POST', `/applications/${id}/works/start`),
  stopWorks: (id: string, reason: string) => call<ApplicationView>('POST', `/applications/${id}/works/stop`, { reason }),
  resumeWorks: (id: string) => call<ApplicationView>('POST', `/applications/${id}/works/resume`),
  requestInspection: (id: string) => call<ApplicationView>('POST', `/applications/${id}/inspection-request`),
  scheduleInspection: (id: string, date: string, committee: string) =>
    call<ApplicationView>('POST', `/officer/applications/${id}/inspection/schedule`, { date, committee }),
  recordInspection: (id: string, outcome: 'APPROVED' | 'CORRECTIONS', note: string) =>
    call<ApplicationView>('POST', `/officer/applications/${id}/inspection/result`, { outcome, note }),
  issueUseLicence: (id: string) => call<ApplicationView>('POST', `/officer/applications/${id}/use-licence`),
  /** Q12: the officer or the Director-General, as the case's legal settings say. */
  declareLapse: (id: string, note: string, asDirector = false) =>
    call<ApplicationView>('POST', `/${asDirector ? 'director' : 'officer'}/applications/${id}/lapse`, { note }),
  rules: () => call<RulesVersion>('GET', '/rules'),
  notifications: () => call<NotificationView[]>('GET', '/notifications'),
  enforcementCases: () => call<EnforcementCaseView[]>('GET', '/enforcement'),
  enforcementCase: (id: string) => call<EnforcementCaseView>('GET', `/enforcement/${id}`),
  openStopOrder: (b: { parcelCadastralId: string; location: string; finding: Offence; description: string; licenceReference: string }) =>
    call<EnforcementCaseView>('POST', '/enforcement', b),
  confirmStopOrder: (id: string) => call<EnforcementCaseView>('POST', `/enforcement/${id}/confirm`),
  notConfirmStopOrder: (id: string, note: string) => call<EnforcementCaseView>('POST', `/enforcement/${id}/not-confirm`, { note }),
  orderMeasure: (id: string, kind: MeasureKind, reasons: string, options: string[], until?: string) =>
    call<EnforcementCaseView>('POST', `/enforcement/${id}/measures`, { kind, reasons, options, until }),
  demolitionCosts: (measureId: string, amountUsd: number) =>
    call<EnforcementCaseView>('POST', `/enforcement/measures/${measureId}/costs`, { amountUsd }),
  recordDisobedience: (id: string, note: string) => call<EnforcementCaseView>('POST', `/enforcement/${id}/disobedience`, { note }),
  decideMeasure: (id: string, measure: Measure, note: string, deadline: string) =>
    call<EnforcementCaseView>('POST', `/enforcement/${id}/decision`, { measure, note, deadline }),
  linkLegalisation: (id: string, applicationReference: string) =>
    call<EnforcementCaseView>('POST', `/enforcement/${id}/legalisation`, { applicationReference }),
  recordReport: (id: string, b: { foundAt: string; witnesses?: string; worksState: string }) =>
    call<EnforcementCaseView>('POST', `/enforcement/${id}/report`, b),
  notifyParty: (id: string, b: { party: Party; recipient: string; notifiedOn: string; how: How }) =>
    call<EnforcementCaseView>('POST', `/enforcement/${id}/notifications`, b),
  fileAppeal: (id: string, b: { kind: AppealKind; against: string; filedOn: string; note?: string }) =>
    call<EnforcementCaseView>('POST', `/enforcement/${id}/appeals`, b),
  appealOutcome: (appealId: string, outcome: Exclude<AppealOutcome, 'PENDING'>, note: string) =>
    call<EnforcementCaseView>('POST', `/enforcement/appeals/${appealId}/outcome`, { outcome, note }),
  closeEnforcement: (id: string, note: string) => call<EnforcementCaseView>('POST', `/enforcement/${id}/close`, { note }),
  issueFine: (id: string, b: { offence: Offence; company: boolean; amountUsd: number; offenderName: string; reasons: string }) =>
    call<EnforcementCaseView>('POST', `/enforcement/${id}/fines`, b),
  finePaid: (fineId: string) => call<EnforcementCaseView>('POST', `/enforcement/fines/${fineId}/paid`),
  fineContested: (fineId: string) => call<EnforcementCaseView>('POST', `/enforcement/fines/${fineId}/contested`),
  stopOrderNoticeUrl: (id: string) => `/api/enforcement/${id}/notice.pdf`,
  fineNoticeUrl: (fineId: string) => `/api/enforcement/fines/${fineId}/notice.pdf`,
  stopOrderStatus: (reference: string) => call<StopOrderStatus>('GET', `/public/stop-orders/${encodeURIComponent(reference)}`),
  markNotificationRead: (id: string) => call<NotificationView>('POST', `/notifications/${id}/read`),
  /** Art. 30: the holder's one request for more time to finish the works. */
  requestWorksExtension: (id: string, reason: string) => call<ApplicationView>('POST', `/applications/${id}/works/extension`, { reason }),
  /** Question 15: the officer or the Director-General, as the case's legal settings say. */
  decideWorksExtension: (id: string, grant: boolean, months: number | null, note: string, asDirector = false) =>
    call<ApplicationView>('POST', `/${asDirector ? 'director' : 'officer'}/applications/${id}/works/extension`, { grant, months, note }),
  rulesVersion: (v: number) => call<RulesVersion>('GET', `/rules/versions/${v}`),
  rulesHistory: () => call<RulesVersion[]>('GET', '/admin/rules/history'),
  changeRules: (settings: RuleSet, note: string) => call<RulesVersion>('POST', '/admin/rules', { settings, note }),
  verifyLicence: (number: string) => call<PublicLicence>('GET', `/public/licences/${encodeURIComponent(number)}`),
  checklist: (id: string) => call<ChecklistItem[]>('GET', `/applications/${id}/checklist`),
  /** Submits a draft; the server uses the facts stored with it. */
  submitDraft: (id: string) => call<ApplicationView>('POST', `/applications/${id}/submit`, {}),
  bodyDocuments: (consultationId: string) => call<DocumentView[]>('GET', `/body/consultations/${consultationId}/documents`),
  bodyDocumentUrl: (consultationId: string, documentId: string) =>
    `/api/body/consultations/${consultationId}/documents/${documentId}/content`,
  documentKinds: () => call<DocumentKind[]>('GET', '/document-kinds'),
  documents: (id: string) => call<DocumentView[]>('GET', `/applications/${id}/documents`),
  uploadDocument: (id: string, kind: string, file: File) => {
    const form = new FormData()
    form.append('kind', kind)
    form.append('file', file)
    return uploadFile<DocumentView>(`/applications/${id}/documents`, form)
  },
  /** Same-origin link; the session cookie authorises the download. */
  documentUrl: (id: string, documentId: string) => `/api/applications/${id}/documents/${documentId}/content`,
  /** Removes a wrong upload while its stage is open (upload again to replace it). */
  removeDocument: (id: string, documentId: string) => call<void>('DELETE', `/applications/${id}/documents/${documentId}`),
  /** The applicant's view of the external opinions on their own case (art. 15). */
  opinions: (id: string) => call<ConsultationView[]>('GET', `/applications/${id}/opinions`),
  /** The logged-in user, or null for a visitor (the server answers 204). */
  me: async (): Promise<Me | null> => (await call<Me | undefined>('GET', '/me')) ?? null,
  /** The API closes the app session and, for a Keycloak login, says where to end the Keycloak session too. */
  logout: () => call<{ logoutUrl?: string } | undefined>('POST', '/logout'),
  eligibility: (r: EligibilityRequest) => call<EligibilityResult>('POST', '/eligibility', r),
  create: (r: CreateApplication) => call<ApplicationView>('POST', '/applications', r),
  submit: (id: string, r: CreateApplication) => call<ApplicationView>('POST', `/applications/${id}/submit`, r),
  corrections: (id: string) => call<ApplicationView>('POST', `/applications/${id}/corrections`),
  get: (id: string) => call<ApplicationView>('GET', `/applications/${id}`),
  /** The caller's own applications, newest first. */
  mine: () => call<QueueItem[]>('GET', '/applications'),
  queue: () => call<QueueItem[]>('GET', '/officer/queue'),
  consultations: (id: string) => call<ConsultationView[]>('GET', `/officer/applications/${id}/consultations`),
  sendConsultations: (id: string, bodies: ConsultationBody[]) =>
    call<ConsultationView[]>('POST', `/officer/applications/${id}/consultations`, { bodies }),
  preliminary: (id: string, outcome: 'APPROVE' | 'REFUSE', note: string) =>
    call<ApplicationView>('POST', `/officer/applications/${id}/preliminary-decision`, { outcome, note }),
  bodyConsultations: () => call<BodyConsultationView[]>('GET', '/body/consultations'),
  giveOpinion: (id: string, result: Opinion, note: string) =>
    call<BodyConsultationView>('POST', `/body/consultations/${id}/opinion`, { result, note }),
  technicalDesigns: (id: string) => call<ApplicationView>('POST', `/applications/${id}/technical-designs`),
  requestExtension: (id: string, reason: string) => call<ApplicationView>('POST', `/applications/${id}/extension`, { reason }),
  decideExtension: (id: string, grant: boolean, months: number | null, note: string, asDirector = false) =>
    call<ApplicationView>('POST', `/${asDirector ? 'director' : 'officer'}/applications/${id}/extension`, { grant, months, note }),
  proposeLicence: (id: string, outcome: 'APPROVE' | 'REFUSE', note: string, worksMonths?: number) =>
    call<ApplicationView>('POST', `/officer/applications/${id}/licence-proposal`, { outcome, note, worksMonths }),
  directorQueue: () => call<QueueItem[]>('GET', '/director/queue'),
  decideLicence: (id: string, outcome: 'APPROVE' | 'REFUSE', note: string) =>
    call<ApplicationView>('POST', `/director/applications/${id}/licence-decision`, { outcome, note }),
  decide: (id: string, outcome: 'COMPLETE' | 'CORRECTIONS', note: string) =>
    call<ApplicationView>('POST', `/officer/applications/${id}/completeness`, { outcome, note }),
}
