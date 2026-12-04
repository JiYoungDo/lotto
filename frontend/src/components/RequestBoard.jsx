import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { deleteRequest, fetchRequests, setRequestDone, writeRequest } from '../api.js'
import { useAuth } from '../auth.js'
import { formatTime } from '../community.js'

const COLORS = ['yellow', 'pink', 'blue', 'green']

// 가설 요청 게시판: "이런 방식으로 번호를 뽑고 싶어요"를 메모처럼 붙여 두면 모두가 보고,
// 관리자가 만들면 '개발 완료'로 표시되어 메모가 흑백으로 바뀝니다.
export default function RequestBoard() {
  const { me } = useAuth()
  const [list, setList] = useState(null)
  const [meta, setMeta] = useState({ maxTitle: 40, maxLength: 500, maxOpen: 5 })
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [busy, setBusy] = useState(false)
  const [msg, setMsg] = useState(null)
  const [showDone, setShowDone] = useState(true)

  const load = () => fetchRequests()
    .then((r) => { setList(r.requests); setMeta({ maxTitle: r.maxTitle, maxLength: r.maxLength, maxOpen: r.maxOpen }) })
    .catch((e) => setMsg(e.message))
  // 로그인 상태가 바뀌면 '내 메모' 표시가 달라지므로 다시 불러옴
  useEffect(() => { load() }, [me?.username])

  const replace = (r) => setList((l) => l.map((x) => (x.id === r.id ? r : x)))

  const onSubmit = async (e) => {
    e.preventDefault()
    setBusy(true); setMsg(null)
    try {
      await writeRequest(title, content)
      setTitle(''); setContent('')
      await load()
      setMsg('메모를 붙였어요. 관리자가 보고 만들면 흑백으로 바뀝니다.')
    } catch (err) { setMsg(err.message) } finally { setBusy(false) }
  }
  const onDelete = async (r) => {
    if (!window.confirm(`'${r.title}' 메모를 뗄까요?`)) return
    try { await deleteRequest(r.id); setList((l) => l.filter((x) => x.id !== r.id)) } catch (e) { setMsg(e.message) }
  }
  const onDone = async (r) => {
    const note = window.prompt(`'${r.title}'을(를) 개발 완료로 표시합니다.\n남길 한마디가 있으면 적어 주세요 (비워도 돼요).`, '')
    if (note === null) return
    try { replace(await setRequestDone(r.id, true, note)) } catch (e) { setMsg(e.message) }
  }
  const onReopen = async (r) => {
    if (!window.confirm(`'${r.title}'을(를) 다시 개발 전으로 되돌릴까요?`)) return
    try { replace(await setRequestDone(r.id, false)) } catch (e) { setMsg(e.message) }
  }

  const open = list?.filter((r) => !r.done) ?? []
  const done = list?.filter((r) => r.done) ?? []
  const myOpen = open.filter((r) => r.mine).length
  const shown = showDone ? [...open, ...done] : open

  return (
    <section className="section band-soft" id="requests">
      <div className="container">
        <div className="section-head">
          <h2 className="display-sm">가설 요청하기</h2>
          <p>
            “이런 방식으로 번호를 뽑아 보고 싶다” 하는 아이디어를 메모로 붙여 주세요. 모두가 함께 보고,
            관리자가 실제로 만들면 메모가 <b>흑백</b>으로 바뀌며 ‘개발 완료’ 도장이 찍힙니다.
          </p>
        </div>

        {me?.loggedIn ? (
          <form className="req-form" onSubmit={onSubmit}>
            <input className="input" placeholder="제목 (예: 홀짝 3:3 조합만)" value={title} maxLength={meta.maxTitle}
                   onChange={(e) => setTitle(e.target.value)} aria-label="요청 제목" />
            <textarea className="input" rows={3} value={content} maxLength={meta.maxLength}
                      placeholder="어떤 규칙으로 번호를 뽑고 싶은지 자유롭게 적어 주세요."
                      onChange={(e) => setContent(e.target.value)} aria-label="요청 내용" />
            <div className="req-form-foot">
              <span className="caption">
                {content.length}/{meta.maxLength}자 · 개발 전 메모는 한 사람당 {meta.maxOpen}개까지{!me.admin && ` (지금 ${myOpen}개)`}
              </span>
              <button className="btn btn-primary btn-sm" type="submit" disabled={busy || !title.trim() || !content.trim()}>메모 붙이기</button>
            </div>
          </form>
        ) : (
          <p className="req-login">
            <Link to="/login">로그인</Link>하면 메모를 붙일 수 있어요. 아직 회원이 아니라면 <Link to="/signup">가입하기</Link>.
          </p>
        )}
        {msg && <p className="notice" style={{ marginTop: 16 }}>{msg}</p>}

        <div className="req-toolbar">
          <span className="caption">개발 전 <b className="num">{open.length}</b> · 개발 완료 <b className="num">{done.length}</b></span>
          {done.length > 0 && (
            <label className="caption req-toggle">
              <input type="checkbox" checked={showDone} onChange={(e) => setShowDone(e.target.checked)} /> 완료된 메모도 보기
            </label>
          )}
        </div>

        {!list ? <p className="empty">불러오는 중…</p> : shown.length === 0 ? (
          <p className="empty">아직 붙은 메모가 없어요. 첫 번째 요청을 남겨 보세요!</p>
        ) : (
          <div className="req-board">
            {shown.map((r) => (
              <article key={r.id} className={`req-note ${r.done ? 'done' : COLORS[r.id % COLORS.length]}`}>
                {r.done && <span className="req-stamp">개발 완료</span>}
                <h3 className="req-title">{r.title}</h3>
                <p className="req-body">{r.content}</p>
                {r.done && r.doneNote && <p className="req-done-note">관리자 · {r.doneNote}</p>}
                <div className="req-meta">
                  <span>{r.nickname}{r.mine && ' (나)'} · {formatTime(r.createdAt)}</span>
                  <span className="req-actions">
                    {me?.admin && (r.done
                      ? <button type="button" onClick={() => onReopen(r)}>되돌리기</button>
                      : <button type="button" onClick={() => onDone(r)}>개발 완료</button>)}
                    {(me?.admin || (r.mine && !r.done)) && <button type="button" onClick={() => onDelete(r)}>떼기</button>}
                  </span>
                </div>
              </article>
            ))}
          </div>
        )}
      </div>
    </section>
  )
}
