// Types mirror the backend DTOs (records in com.toeicpractice.*).

export type GroupType = 'SINGLE' | 'PASSAGE' | 'DOUBLE' | 'TRIPLE'
export type TestStatus = 'EMPTY' | 'DRAFT' | 'PUBLISHED'
export type JobStatus = 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED'
export type ExamMode = 'FULL_READING' | 'PART'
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

export interface ExamView {
  summary: ExamSummary
  timeLimitSeconds: number | null
  partScores: { part: number; correct: number; total: number }[]
  groups: ExamGroup[]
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
    let authRequired = false
    try {
      const data = await res.json()
      if (data?.message) message = data.message
      authRequired = data?.authRequired === true
    } catch {
      // body was not JSON
    }
    // A call without a valid session (expired, backend restarted): let the login gate show the login form again.
    if (res.status === 401 && authRequired) window.dispatchEvent(new Event(AUTH_REQUIRED_EVENT))
    throw new Error(message)
  }
  const text = await res.text()
  return (text ? JSON.parse(text) : undefined) as T
}

/** Fired when the backend answers 401 because the session is missing or expired. */
export const AUTH_REQUIRED_EVENT = 'auth-required'

/** LEARNER = the shared practice account; ADMIN can also manage the library. */
export type Role = 'LEARNER' | 'ADMIN'

export interface Me {
  authenticated: boolean
  username: string | null
  role: Role | null
}

export const auth = {
  me: () => request<Me>('GET', '/api/auth/me'),
  login: (username: string, password: string) => request<Me>('POST', '/api/auth/login', { username, password }),
  logout: () => request<Me>('POST', '/api/auth/logout'),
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
  createExam: (body: { mode: ExamMode; part?: number; questionCount?: number; bookIds: number[] }) =>
    request<ExamSummary>('POST', '/api/exams', body),
  exam: (id: number) => request<ExamView>('GET', `/api/exams/${id}`),
  answer: (examId: number, questionId: number, choice: Letter | null) =>
    request<void>('PUT', `/api/exams/${examId}/answers`, { questionId, choice }),
  submit: (examId: number) => request<ExamView>('POST', `/api/exams/${examId}/submit`),
  deleteExam: (id: number) => request<void>('DELETE', `/api/exams/${id}`),
  explain: (questionId: number) =>
    request<{ explanation: string }>('POST', `/api/questions/${questionId}/explanation`),
}

export const GROUP_TYPE_LABEL: Record<GroupType, string> = {
  SINGLE: 'Câu đơn',
  PASSAGE: 'Đoạn đơn',
  DOUBLE: 'Đoạn đôi',
  TRIPLE: 'Đoạn ba',
}
