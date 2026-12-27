import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { answerFixed, fetchFixed } from '../api.js'
import { useDrawEvents } from '../drawEvents.js'
import { notifyFixedChanged, onFixedChanged } from '../fixed.js'

// "1205회도 고정 번호 5줄로 구매하셨습니까?" 질문 배너. 답을 기다리는 회차가 있을 때만 보인다.
// compact 이면 상단에 얇게 (모든 화면), 아니면 고정 번호 화면 안에 크게.
export default function FixedPrompt({ compact = false }) {
  const [prompts, setPrompts] = useState([])
  const [busy, setBusy] = useState(false)
  const [msg, setMsg] = useState(null)

  const load = () => fetchFixed().then((d) => setPrompts(d.prompts || [])).catch(() => setPrompts([]))
  useEffect(() => { load() }, [])
  useEffect(() => onFixedChanged(load), [])
  useDrawEvents(() => load())   // 추첨이 끝나면 다음 회차 질문이 새로 생김

  const answer = async (p, purchased) => {
    setBusy(true)
    try {
      const r = await answerFixed(p.round, purchased)
      setMsg(r.message)
      notifyFixedChanged()
    } catch (e) {
      setMsg(e.message)
    } finally {
      setBusy(false)
    }
  }

  if (prompts.length === 0) {
    return msg && !compact ? <p className="notice" style={{ marginTop: 0 }}>{msg}</p> : null
  }

  const p = prompts[0]   // 다음 회차부터 하나씩 묻는다
  const question = (
    <>
      <b>{p.round}회</b>{p.drawn ? '' : '도'} 고정 번호 <b>{p.count}줄</b>로 구매하셨습니까?
      {p.drawn && <span className="caption"> (이미 추첨된 회차예요. 샀다면 결과를 바로 확인할 수 있어요)</span>}
    </>
  )
  const buttons = (
    <div className="fixed-ask-actions">
      <button type="button" className="btn btn-primary btn-sm" disabled={busy} onClick={() => answer(p, true)}>네, 샀어요</button>
      <button type="button" className="btn btn-secondary btn-sm" disabled={busy} onClick={() => answer(p, false)}>이번엔 안 샀어요</button>
    </div>
  )

  if (compact) {
    return (
      <div className="fixed-ask-bar">
        <div className="container fixed-ask-inner">
          <span>🎟️ {question} <Link to="/fixed" className="fixed-ask-link">고정 번호 보기</Link></span>
          {buttons}
        </div>
      </div>
    )
  }
  return (
    <div className="fixed-ask-card">
      <div className="title-md">{question}</div>
      <p className="caption">
        "네"를 누르면 고정 번호 {p.missing}줄을 {p.round}회 번호로 저장해 결과를 확인할 수 있어요.
        "안 샀어요"를 누르면 {p.round}회에는 이 조합의 선점을 풀어 다른 회원이 쓸 수 있게 합니다. 다음 회차에는 다시 선점해요.
      </p>
      {buttons}
      {msg && <p className="notice">{msg}</p>}
    </div>
  )
}
