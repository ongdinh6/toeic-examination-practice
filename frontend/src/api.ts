// Types mirror the backend DTOs (records in com.toeicpractice.*).

export type GroupType = 'SINGLE' | 'PASSAGE' | 'DOUBLE' | 'TRIPLE'
export type TestStatus = 'EMPTY' | 'DRAFT' | 'PUBLISHED'
export type JobStatus = 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED'
export type ExamMode = 'FULL_READING' | 'PART' | 'MISTAKES' | 'TEST'
export type ExamStatus = 'IN_PROGRESS' | 'SUBMITTED'
export type Letter = 'A' | 'B' | 'C' | 'D'
export const LETTERS: Letter[] = ['A', 'B', 'C', 'D']

export interface JobView {
  id: number
  testId: number
  status: JobStatus
  currentStep: string | null
  error: string | null
  inputTokens: number
  outputTokens: number
  cacheReadTokens: number
  cacheWriteTokens: number
}

export interface TestSummary {
  id: number
  number: number
  status: TestStatus
  questionCount: number
  questionsPerPart: Record<string, number>
  warnings: string[]
  latestJob: JobView | null
  openReports: number
  /** questions whose explanation has not been written yet */
  missingExplanations: number
}

export interface BookView {
  id: number
  name: string
  section: 'READING' | 'LISTENING'
  tests: TestSummary[]
}

export interface FileView {
  id: number
  name: string
  mimeType: string
  pageCount: number | null
  sizeBytes: number
}

export interface QuestionView {
  id: number
  number: number
  prompt: string
  optionA: string | null
  optionB: string | null
  optionC: string | null
  optionD: string | null
  answer: string | null
  explanation: string | null
  reports: ReportView[]
}

export interface ReportView {
  id: number
  questionId: number
  examId: number | null
  reason: string
  suggestedPrompt: string | null
  suggestedOptionA: string | null
  suggestedOptionB: string | null
  suggestedOptionC: string | null
  suggestedOptionD: string | null
  suggestedAnswer: string | null
  suggestedPassage: string | null
  status: 'OPEN' | 'RESOLVED'
  createdAt: string
}

/** The editable content of one question (used by edit, add and report forms). */
export interface QuestionFields {
  prompt: string
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  answer: string
}

export const EMPTY_QUESTION: QuestionFields = { prompt: '', optionA: '', optionB: '', optionC: '', optionD: '', answer: '' }

export interface GroupView {
  id: number
  part: number
  groupType: GroupType
  ordinal: number
  title: string | null
  passage: string | null
  pages: number[]
  questions: QuestionView[]
}

export interface TestDetail {
  id: number
  bookId: number
  bookName: string
  number: number
  status: TestStatus
  questionFileId: number
  warnings: string[]
  openReportsPerPart: Record<string, number>
  groups: GroupView[]
}

/** Progress of writing explanations into the database, one test after another. */
export interface ExplanationStatus {
  running: boolean
  current: string | null
  waiting: number
  error: string | null
}

export interface TestSpec {
  number: number
  pageFrom: number
  pageTo: number
  keyFileId: number | null
  keyPageFrom: number | null
  keyPageTo: number | null
}

export interface ExamSummary {
  id: number
  title: string
  mode: ExamMode
  part: number | null
  status: ExamStatus
  createdAt: string
  submittedAt: string | null
  correctCount: number | null
  totalCount: number
}

export interface ExamItem {
  questionId: number
  displayNumber: number
  prompt: string
  options: Record<Letter, string | null>
  choice: Letter | null
  answer: Letter | null
  correct: boolean | null
  explanation: string | null
  reported: boolean
}

export interface ExamGroup {
  groupId: number
  part: number
  groupType: GroupType
  title: string | null
  passage: string | null
  source: string | null
  questionFileId: number | null
  pages: number[]
  questions: ExamItem[]
  rawPassage: string | null
}

export interface PartScore {
  part: number
  correct: number
  total: number
}

/** Questions whose latest answer was wrong. */
export interface Mistakes {
  total: number
  perPart: Record<string, number>
}

export interface ExamView {
  summary: ExamSummary
  timeLimitSeconds: number | null
  partScores: PartScore[]
  groups: ExamGroup[]
  /** false when the admin looks at a learner's exam: read-only */
  mine: boolean
}

export interface UsernameCheck {
  username: string
  available: boolean
  message: string | null
  suggestions: string[]
}

export interface LearnerSummary {
  id: number
  username: string
  role: Role
  /** animal icon key (avatars.ts) */
  avatar: string
  locked: boolean
  createdAt: string
  lastLoginAt: string | null
  examCount: number
  submittedCount: number
  averagePercent: number | null
  lastExamAt: string | null
}

export interface Journal {
  partScores: PartScore[]
  exams: ExamSummary[]
}

export interface LearnerDetail {
  learner: LearnerSummary
  journal: Journal
}

/** The logged-in account's own profile. `account` and `journal` are null for the accounts in the config. */
export interface Profile {
  username: string
  role: Role
  avatar: string
  registered: boolean
  account: LearnerSummary | null
  journal: Journal | null
  avatars: string[]
}

/** An error answered by the backend; `data` is its JSON body (e.g. `suggestions` for a taken username). */
export class ApiError extends Error {
  status: number
  data: Record<string, unknown> | null
  constructor(message: string, status: number, data: Record<string, unknown> | null) {
    super(message)
    this.status = status
    this.data = data
  }
}

async function request<T>(method: string, url: string, body?: unknown): Promise<T> {
  const init: RequestInit = { method }
  if (body instanceof FormData) {
    init.body = body
  } else if (body !== undefined) {
    init.headers = { 'Content-Type': 'application/json' }
    init.body = JSON.stringify(body)
  }
  const res = await fetch(url, init)
  if (!res.ok) {
    let message = `${res.status} ${res.statusText}`
    let data: Record<string, unknown> | null = null
    try {
      data = await res.json()
      if (typeof data?.message === 'string') message = data.message
    } catch {
      // body was not JSON
    }
    // A call without a valid session (expired, backend restarted): let the login gate show the login form again.
    if (res.status === 401 && data?.authRequired === true) window.dispatchEvent(new Event(AUTH_REQUIRED_EVENT))
    throw new ApiError(message, res.status, data)
  }
  const text = await res.text()
  return (text ? JSON.parse(text) : undefined) as T
}

/** Fired when the backend answers 401 because the session is missing or expired. */
export const AUTH_REQUIRED_EVENT = 'auth-required'

/** LEARNER = a registered learner or the shared practice account; ADMIN can also manage the library and learners. */
export type Role = 'LEARNER' | 'ADMIN'

export interface Me {
  authenticated: boolean
  username: string | null
  role: Role | null
  /** animal icon key (avatars.ts) */
  avatar: string | null
  /** a self-registered account: can change its password and icon here (config accounts cannot) */
  registered: boolean
}

export const auth = {
  me: () => request<Me>('GET', '/api/auth/me'),
  login: (username: string, password: string) => request<Me>('POST', '/api/auth/login', { username, password }),
  logout: () => request<Me>('POST', '/api/auth/logout'),
  register: (username: string, password: string) =>
    request<Me>('POST', '/api/auth/register', { username, password }),
  checkUsername: (username: string) =>
    request<UsernameCheck>('GET', `/api/auth/username-check?username=${encodeURIComponent(username)}`),
}

/** Admin only: registered learners and their study journal. */
/** Same as RESET_PASSWORD in the backend's AuthService. */
export const DEFAULT_PASSWORD = '000000'

export const learners = {
  list: () => request<LearnerSummary[]>('GET', '/api/admin/learners'),
  get: (id: number) => request<LearnerDetail>('GET', `/api/admin/learners/${id}`),
  setLocked: (id: number, locked: boolean) =>
    request<LearnerSummary>('PUT', `/api/admin/learners/${id}/lock`, { locked }),
  setRole: (id: number, role: Role) => request<LearnerSummary>('PUT', `/api/admin/learners/${id}/role`, { role }),
  /** Sets the password to DEFAULT_PASSWORD and logs the learner out. */
  resetPassword: (id: number) => request<void>('POST', `/api/admin/learners/${id}/reset-password`),
}

/** The logged-in account itself. */
export const profile = {
  get: () => request<Profile>('GET', '/api/profile'),
  setAvatar: (avatar: string) => request<Profile>('PUT', '/api/profile/avatar', { avatar }),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('PUT', '/api/profile/password', { currentPassword, newPassword }),
}

export const api = {
  books: () => request<BookView[]>('GET', '/api/books'),
  createBook: (name: string) => request<BookView>('POST', '/api/books', { name, section: 'READING' }),
  files: () => request<FileView[]>('GET', '/api/files'),
  upload: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return request<FileView>('POST', '/api/files', form)
  },
  pageUrl: (fileId: number, page: number) => `/api/files/${fileId}/pages/${page}`,
  startImport: (body: { bookId: number; questionFileId: number; keyFileId: number | null; tests: TestSpec[] }) =>
    request<{ jobIds: number[] }>('POST', '/api/imports', body),
  jobs: () => request<JobView[]>('GET', '/api/imports/jobs'),
  retryJob: (id: number) => request<{ jobId: number }>('POST', `/api/imports/jobs/${id}/retry`),
  retryAllFailed: () => request<{ jobIds: number[] }>('POST', '/api/imports/jobs/retry-failed'),
  test: (id: number) => request<TestDetail>('GET', `/api/tests/${id}`),
  publish: (id: number) => request<void>('POST', `/api/tests/${id}/publish`),
  unpublish: (id: number) => request<void>('POST', `/api/tests/${id}/unpublish`),
  updateGroup: (id: number, body: { title: string | null; passage: string | null; groupType: GroupType }) =>
    request<void>('PUT', `/api/groups/${id}`, body),
  updateQuestion: (id: number, body: Omit<QuestionFields, 'answer'> & { answer: string | null }) =>
    request<QuestionView>('PUT', `/api/questions/${id}`, body),
  createGroup: (
    testId: number,
    body: { part: number; groupType: GroupType; title: string; passage: string; questions: QuestionFields[] },
  ) => request<{ groupId: number }>('POST', `/api/tests/${testId}/groups`, body),
  addQuestion: (groupId: number, body: QuestionFields) =>
    request<QuestionView>('POST', `/api/groups/${groupId}/questions`, body),
  deleteGroup: (id: number) => request<void>('DELETE', `/api/groups/${id}`),
  deleteQuestion: (id: number) => request<void>('DELETE', `/api/questions/${id}`),
  reportQuestion: (
    questionId: number,
    body: {
      examId: number | null
      reason: string
      suggestedPrompt: string
      suggestedOptionA: string
      suggestedOptionB: string
      suggestedOptionC: string
      suggestedOptionD: string
      suggestedAnswer: string
      suggestedPassage: string | null
    },
  ) => request<ReportView>('POST', `/api/questions/${questionId}/reports`, body),
  resolveReport: (id: number) => request<void>('POST', `/api/reports/${id}/resolve`),
  reopenReport: (id: number) => request<void>('POST', `/api/reports/${id}/reopen`),
  exams: () => request<ExamSummary[]>('GET', '/api/exams'),
  mistakes: () => request<Mistakes>('GET', '/api/exams/mistakes'),
  /** `testIds`: tests to take questions from, of any books (none = all). TEST takes exactly one, whole or one part. */
  createExam: (body: { mode: ExamMode; part?: number; questionCount?: number; testIds?: number[] }) =>
    request<ExamSummary>('POST', '/api/exams', body),
  exam: (id: number) => request<ExamView>('GET', `/api/exams/${id}`),
  answer: (examId: number, questionId: number, choice: Letter | null) =>
    request<void>('PUT', `/api/exams/${examId}/answers`, { questionId, choice }),
  submit: (examId: number) => request<ExamView>('POST', `/api/exams/${examId}/submit`),
  deleteExam: (id: number) => request<void>('DELETE', `/api/exams/${id}`),
  explanationStatus: () => request<ExplanationStatus>('GET', '/api/explanations/status'),
  generateExplanations: () => request<ExplanationStatus>('POST', '/api/explanations/generate'),
  updateExplanation: (questionId: number, explanation: string) =>
    request<{ explanation: string | null }>('PUT', `/api/questions/${questionId}/explanation`, { explanation }),
}

export const GROUP_TYPE_LABEL: Record<GroupType, string> = {
  SINGLE: 'Câu đơn',
  PASSAGE: 'Đoạn đơn',
  DOUBLE: 'Đoạn đôi',
  TRIPLE: 'Đoạn ba',
}
