import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, GROUP_TYPE_LABEL, LETTERS, type GroupType, type GroupView, type QuestionView, type TestDetail } from '../api'
import Passage from '../components/Passage'

/** Side-by-side review: original page images on the left, extracted data (editable) on the right. */
export default function ReviewTest() {
  const id = Number(useParams().id)
  const [test, setTest] = useState<TestDetail | null>(null)
  const [part, setPart] = useState(5)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    api.test(id).then(setTest).catch((e) => setError(e.message))
  }, [id])
  useEffect(load, [load])

  if (error) return <p className="error">{error}</p>
  if (!test) return <p className="muted">Đang tải…</p>

  const togglePublish = async () => {
    setError(null)
    try {
      await (test.status === 'PUBLISHED' ? api.unpublish(test.id) : api.publish(test.id))
      load()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  return (
    <div className="stack">
      <section className="card">
        <Link to="/library">← Thư viện</Link>
        <h2>
          {test.bookName} – Test {test.number}{' '}
          <span className={`badge ${test.status.toLowerCase()}`}>{test.status}</span>
        </h2>
        {test.warnings.length > 0 && (
          <ul className="warn-text">
            {test.warnings.map((w) => (
              <li key={w}>{w}</li>
            ))}
          </ul>
        )}
        <div className="row">
          {[5, 6, 7].map((p) => (
            <button key={p} className={p === part ? 'primary' : ''} onClick={() => setPart(p)}>
              Part {p}
            </button>
          ))}
          <span className="spacer" />
          <button className={test.status === 'PUBLISHED' ? '' : 'primary'} onClick={togglePublish}>
            {test.status === 'PUBLISHED' ? 'Bỏ publish' : 'Publish đề này'}
          </button>
        </div>
        {error && <p className="error">{error}</p>}
      </section>
      {test.groups
        .filter((g) => g.part === part)
        .map((g) => (
          <GroupEditor key={g.id} group={g} fileId={test.questionFileId} onSaved={load} />
        ))}
    </div>
  )
}

function GroupEditor({ group, fileId, onSaved }: { group: GroupView; fileId: number; onSaved: () => void }) {
  const [title, setTitle] = useState(group.title ?? '')
  const [passage, setPassage] = useState(group.passage ?? '')
  const [groupType, setGroupType] = useState<GroupType>(group.groupType)
  const [editing, setEditing] = useState(false)
  const [showPages, setShowPages] = useState(false)
  const [status, setStatus] = useState<string | null>(null)

  const save = async () => {
    try {
      await api.updateGroup(group.id, { title: title || null, passage: passage || null, groupType })
      setStatus('Đã lưu')
      setEditing(false)
      onSaved()
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  const numbers = group.questions.map((q) => q.number)
  return (
    <section className="card review-group">
      <div className="row">
        <strong>
          Câu {Math.min(...numbers)}
          {numbers.length > 1 ? `–${Math.max(...numbers)}` : ''}
        </strong>
        <span className="badge">{GROUP_TYPE_LABEL[group.groupType]}</span>
        <span className="muted">Trang {group.pages.join(', ') || '?'}</span>
        <span className="spacer" />
        {group.pages.length > 0 && (
          <button className="link" onClick={() => setShowPages(!showPages)}>
            {showPages ? 'Ẩn trang gốc' : 'Xem trang gốc'}
          </button>
        )}
        {group.part !== 5 && (
          <button className="link" onClick={() => setEditing(!editing)}>
            {editing ? 'Hủy' : 'Sửa đoạn văn'}
          </button>
        )}
      </div>
      <div className={showPages ? 'split' : ''}>
        {showPages && (
          <div className="split-left">
            {group.pages.map((p) => (
              <img key={p} className="page-img" src={api.pageUrl(fileId, p)} alt={`Trang ${p}`} />
            ))}
          </div>
        )}
        <div className={showPages ? 'split-right' : ''}>
          {group.part !== 5 &&
            (editing ? (
              <div className="form">
                <label>
                  Loại
                  <select value={groupType} onChange={(e) => setGroupType(e.target.value as GroupType)}>
                    {(['PASSAGE', 'DOUBLE', 'TRIPLE'] as GroupType[]).map((t) => (
                      <option key={t} value={t}>
                        {GROUP_TYPE_LABEL[t]}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Tiêu đề
                  <input value={title} onChange={(e) => setTitle(e.target.value)} />
                </label>
                <label>
                  Đoạn văn (Markdown; chỗ trống Part 6 ghi [[131]]; nhiều văn bản ngăn bằng dòng ---)
                  <textarea rows={16} value={passage} onChange={(e) => setPassage(e.target.value)} />
                </label>
                <button className="primary" onClick={save}>
                  Lưu đoạn văn
                </button>
              </div>
            ) : (
              <>
                {group.title && <div className="group-title">{group.title}</div>}
                {group.passage && <Passage text={group.passage} />}
              </>
            ))}
          {status && <p className="muted">{status}</p>}
          {group.questions.map((q) => (
            <QuestionEditor key={q.id} q={q} />
          ))}
        </div>
      </div>
    </section>
  )
}

function QuestionEditor({ q }: { q: QuestionView }) {
  const [draft, setDraft] = useState(q)
  const [status, setStatus] = useState<string | null>(null)
  const dirty = JSON.stringify(draft) !== JSON.stringify(q)

  const save = async () => {
    try {
      const { prompt, optionA, optionB, optionC, optionD, answer } = draft
      await api.updateQuestion(q.id, { prompt, optionA, optionB, optionC, optionD, answer })
      Object.assign(q, draft)
      setStatus('Đã lưu')
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  const field = (key: 'optionA' | 'optionB' | 'optionC' | 'optionD', letter: string) => (
    <label className="inline option-edit" key={key}>
      <input
        type="radio"
        name={`ans-${q.id}`}
        checked={draft.answer === letter}
        onChange={() => setDraft({ ...draft, answer: letter })}
        title="Đáp án đúng"
      />
      ({letter})
      <input value={draft[key] ?? ''} onChange={(e) => setDraft({ ...draft, [key]: e.target.value })} />
    </label>
  )

  return (
    <div className={`question ${draft.answer ? '' : 'missing'}`}>
      <div className="row">
        <strong>{q.number}.</strong>
        <input className="grow" value={draft.prompt} onChange={(e) => setDraft({ ...draft, prompt: e.target.value })} />
      </div>
      {LETTERS.map((l) => field(`option${l}` as 'optionA', l))}
      {!draft.answer && <div className="warn-text">Chưa có đáp án — chọn nút tròn cạnh đáp án đúng</div>}
      {dirty && (
        <button className="primary small" onClick={save}>
          Lưu câu {q.number}
        </button>
      )}
      {status && <span className="muted"> {status}</span>}
    </div>
  )
}
