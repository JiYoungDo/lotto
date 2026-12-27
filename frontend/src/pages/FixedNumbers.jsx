import { useEffect, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { addFixed, deleteFixed, fetchFixed, updateFixedMemo } from '../api.js'
import { useAuth } from '../auth.js'
import Balls from '../components/Balls.jsx'
import FixedPrompt from '../components/FixedPrompt.jsx'
import { useDrawEvents } from '../drawEvents.js'
import { notifyFixedChanged, onFixedChanged } from '../fixed.js'

// 고정 번호: 매주 같은 번호로 사는 회원이 조합을 등록해 두면 매 회차 그 조합을 선점하고, 회차마다 샀는지 묻는다
export default function FixedNumbers() {
  const { me, refresh } = useAuth()
  const [data, setData] = useState(null)
  const [msg, setMsg] = useState(null)

  const load = () => fetchFixed().then(setData).catch(async (e) => {
    setMsg(e.message)
    if (e.status === 401) await refresh()
  })
  useEffect(() => { if (me?.loggedIn) load() }, [me?.loggedIn]) // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => onFixedChanged(load), []) // eslint-disable-line react-hooks/exhaustive-deps
  useDrawEvents(() => { if (me?.loggedIn) load() })

  if (!me) return null
  if (!me.loggedIn) return <Navigate to="/login" replace />

  const sets = data?.sets || []
  const full = data ? sets.length >= data.max : false

  const onMemo = async (f) => {
    const memo = window.prompt('메모 (50자까지, 비우면 삭제)', f.memo || '')
    if (memo === null) return
    try { await updateFixedMemo(f.id, memo); await load() } catch (e) { setMsg(e.message) }
  }
  const onDelete = async (f) => {
    if (!window.confirm(`고정 번호 ${f.numbers.join(', ')} 를 지울까요?\n선점이 바로 풀리고, 이미 저장한 회차 번호는 그대로 남아요.`)) return
    try { const r = await deleteFixed(f.id); setMsg(r.message); notifyFixedChanged() } catch (e) { setMsg(e.message) }
  }

  return (
    <>
      <section className="hero-dark">
        <div className="container hero-grid">
          <div>
            <span className="badge badge-dark">마이페이지 · 고정 번호</span>
            <h1 className="display-mega">매주 같은<br />번호 관리</h1>
            <p className="lead">
              매주 같은 번호로 사신다면 고정 번호로 등록해 두세요. 매 회차 그 조합을 내 몫으로 선점해 다른 회원은 저장할 수 없고,
              회차마다 "이번 회차도 샀나요?"라고 물어 한 번에 기록해 드려요.
            </p>
            <div className="hero-actions">
              <a className="btn btn-primary btn-lg" href="#fixed-add">고정 번호 등록</a>
              <Link className="btn btn-outline-dark btn-lg" to="/mypage">마이페이지로</Link>
            </div>
          </div>
          <div className="hero-cards">
            <div className="card-dark card-back">
              <div className="card-label">다음 회차</div>
              <div className="card-stat" style={{ fontSize: 32, marginBottom: 0 }}>{data ? `${data.nextRound}회` : '-'}</div>
            </div>
            <div className="card-dark card-main">
              <div className="card-label">등록한 고정 번호</div>
              <div className="card-stat">{data ? sets.length : '-'}<span style={{ fontSize: 24 }}> / {data?.max ?? '-'}줄</span></div>
              <div className="card-row"><span>{data ? `${data.nextRound}회` : '이번 회차'} 선점 중</span><span className="num">{data ? `${data.reserved}줄` : '-'}</span></div>
              <div className="card-row"><span>지금까지 산 횟수</span><span className="num">{data ? `${sets.reduce((s, f) => s + f.bought, 0)}줄` : '-'}</span></div>
              <div className="card-row"><span>5등 이상</span><span className="num">{data ? `${sets.reduce((s, f) => s + f.wins, 0)}번` : '-'}</span></div>
            </div>
          </div>
        </div>
      </section>

      <section className="section band-soft">
        <div className="container">
          <div className="section-head">
            <h2 className="display-sm">이번 회차 확인</h2>
            <p>회차마다 고정 번호로 샀는지 한 번만 답하면 됩니다. 답하지 않아도 선점은 유지되고, 추첨이 지난 뒤에도 바로 지난 회차까지는 답할 수 있어요.</p>
          </div>
          <FixedPrompt key={data?.nextRound} />
          {data && data.prompts.length === 0 && (
            <div className="feature-card">
              <p className="empty" style={{ margin: 0 }}>
                {sets.length === 0 ? '고정 번호를 등록하면 회차마다 여기서 구매 여부를 물어봐요.' : '답할 회차가 없어요. 이번 회차는 이미 기록했어요.'}
              </p>
            </div>
          )}
          {data && data.checks.length > 0 && (
            <div className="fixed-checks">
              {data.checks.map((c) => (
                <span key={c.round} className={'result-chip ' + (c.purchased ? 'win' : 'lose')} title={c.at}>
                  {c.round}회 {c.purchased ? '샀어요' : '안 샀어요'}
                </span>
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="section">
        <div className="container">
          <div className="section-head">
            <h2 className="display-sm">내 고정 번호</h2>
            <p>
              한 사람이 {data?.max ?? 10}줄까지 등록할 수 있고, 한 조합은 한 명만 고정할 수 있어요.
              선점 중인 고정 번호는 그 회차 선점 슬롯을 한 줄씩 쓰고, 샀다고 답해 저장할 때는 슬롯이 더 들지 않아요.
            </p>
          </div>
          {msg && <p className="notice" style={{ marginTop: 0, marginBottom: 16 }}>{msg}</p>}
          {!data ? (
            <div className="feature-card"><p className="empty">불러오는 중…</p></div>
          ) : sets.length === 0 ? (
            <div className="feature-card"><p className="empty">아직 고정 번호가 없어요. 아래에서 매주 사는 번호를 등록해 보세요.</p></div>
          ) : (
            <div className="fixed-list">
              {sets.map((f) => (
                <div key={f.id} className="feature-card fixed-item">
                  <div className="fixed-item-head">
                    <div className="fixed-balls"><Balls numbers={f.numbers} /></div>
                    <div className="row-actions">
                      <button className="btn btn-secondary btn-sm" type="button" onClick={() => onMemo(f)}>메모</button>
                      <button className="btn btn-danger btn-sm" type="button" onClick={() => onDelete(f)}>삭제</button>
                    </div>
                  </div>
                  <div className="fixed-meta caption">
                    {f.memo && <span className="role-badge">{f.memo}</span>}
                    <span>{f.startRound}회부터 선점</span>
                    <span>산 횟수 {f.bought}번</span>
                    <span>5등 이상 {f.wins}번</span>
                    <span>최고 {f.best == null ? '-' : `${f.best}개 일치`}</span>
                  </div>
                  {f.history.length > 0 && (
                    <div className="fixed-history">
                      {f.history.map((h) => (
                        <span key={h.round} className={'result-chip ' + (!h.drawn ? 'pending' : h.matchCount >= 3 ? 'win' : 'lose')}>
                          {h.round}회 {!h.drawn ? '추첨 전' : h.matchCount >= 3 ? h.rank : `${h.matchCount}개`}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}

          <AddFixed full={full} max={data?.max} nextRound={data?.nextRound}
                    onAdded={(m) => { setMsg(m); notifyFixedChanged() }} />

          <div className="setting-help">
            <div>
              <h3>선점은 어떻게 되나요?</h3>
              <p>등록한 회차부터 매 회차 그 조합은 내 몫으로 잡혀, 조합 현황에서도 소진된 조합으로 셉니다. "이번엔 안 샀어요"라고 답한 회차만 선점이 풀리고, 다음 회차에는 다시 선점해요.</p>
            </div>
            <div>
              <h3>안내</h3>
              <p>같은 번호를 계속 사도 당첨 확률은 매 회차 8,145,060분의 1로 같아요. 여기서는 번호만 기록하며 구매는 되지 않습니다. 복권은 공식 판매처에서 만 19세 이상만 살 수 있어요.</p>
            </div>
          </div>
        </div>
      </section>
    </>
  )
}

function AddFixed({ full, max, nextRound, onAdded }) {
  const [nums, setNums] = useState(['', '', '', '', '', ''])
  const [memo, setMemo] = useState('')
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)

  const onSubmit = async (e) => {
    e.preventDefault()
    setError(null)
    setBusy(true)
    try {
      const r = await addFixed(nums.map(Number), memo)
      onAdded(r.message)
      setNums(['', '', '', '', '', '']); setMemo('')
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="feature-card" id="fixed-add" style={{ marginTop: 24 }}>
      <div className="title-md">고정 번호 등록</div>
      <p className="caption">
        {full ? `고정 번호는 ${max}줄까지 등록할 수 있어요. 하나를 지운 뒤 등록하세요.`
          : `${nextRound ? `${nextRound}회` : '다음 회차'}부터 매 회차 선점합니다. 이번 회차에 다른 회원이 이미 저장한 조합은 고정할 수 없어요.`}
      </p>
      <form onSubmit={onSubmit}>
        <div className="manual-grid">
          <div>
            <label className="field-label">번호 6개</label>
            <div className="num-grid">
              {nums.map((v, i) => (
                <input key={i} className="input" type="number" min="1" max="45" required value={v} aria-label={`번호 ${i + 1}`} disabled={full}
                       onChange={(e) => setNums(nums.map((x, j) => (j === i ? e.target.value : x)))} />
              ))}
            </div>
          </div>
          <div>
            <label className="field-label" htmlFor="f-memo">메모 (예: 가족 생일)</label>
            <input className="input" id="f-memo" maxLength={50} value={memo} disabled={full} onChange={(e) => setMemo(e.target.value)} />
          </div>
        </div>
        <div><button className="btn btn-primary" type="submit" disabled={full || busy}>등록</button></div>
      </form>
      {error && <p className="notice">{error}</p>}
    </div>
  )
}
