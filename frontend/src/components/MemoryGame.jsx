import { useCallback, useEffect, useRef, useState } from 'react'
import { drawBall, fitCanvas, fitText, pick, useGameScores } from '../gameScores.js'
import GameRanking, { GameFoot } from './GameRanking.jsx'

// 번호 기억: 추첨기가 공을 하나씩 뽑아 보여 주면, 숨긴 뒤 1~45 번호판에서 뽑힌 번호를 모두 찾는 기억력 게임.
// 레벨이 오를수록 뽑는 공이 늘고(3개 → 최대 7개, 로또 6개 + 보너스) 보여 주는 시간이 짧아집니다.
// 틀린 번호를 누르거나 시간 안에 다 못 찾으면 목숨이 하나 줄어요.
// 점수 규칙(공 하나 10점, 실수 없이 다 찾으면 공 수 × 5점 보너스)은 서버 GameService.GAMES 의 memory 와 맞춰야 합니다.

const H = 400
const COLS = 9
const BOARD_TOP = 150
const ROW_H = 48
const SLOT_Y = 104
const LIVES = 3
const MAX_PICK = 7
const HOLD = 0.8        // 다 보여 준 뒤 숨기기 전까지 (초)
const RESULT = 1.2      // 판 결과를 보여 주는 시간 (초)
const POINT = 10
const PERFECT = 5       // 공 하나당 완벽 보너스

const QUIPS = [
  '이 기억력이면 지난주 당첨 번호도 외우겠어요',
  '번호는 외웠는데 추첨기가 안 따라 주네요',
  '기억력은 1등, 당첨은… 다음 주에',
  '뽑힌 번호를 다 외워도 다음 회차는 또 새로 뽑혀요',
  '머릿속 추첨기는 오늘도 열심히 돌았습니다',
]

const pickCount = (level) => Math.min(MAX_PICK, 2 + level)
const showGap = (level) => Math.max(0.45, 0.9 - 0.06 * (level - 1))
const inputTime = (k) => 3 + 1.4 * k

function drawNumbers(k) {
  const pool = Array.from({ length: 45 }, (_, i) => i + 1)
  for (let i = pool.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[pool[i], pool[j]] = [pool[j], pool[i]]
  }
  return pool.slice(0, k)
}

function freshGame() {
  return { state: 'ready', level: 1, score: 0, lives: LIVES, found: 0, rounds: 0, quip: '', pops: [], shake: 0,
    phase: 'show', phaseT: 0, drawn: [], hit: new Set(), wrong: new Set(), mistakes: 0, timeLeft: 0, outcome: null }
}

function newRound(g) {
  const k = pickCount(g.level)
  g.phase = 'show'
  g.phaseT = 0
  g.drawn = drawNumbers(k)
  g.hit = new Set()
  g.wrong = new Set()
  g.mistakes = 0
  g.outcome = null
}

// 번호판 배치: 1~45 를 9칸 × 5줄로
function board(width) {
  const cellW = (width - 24) / COLS
  const r = Math.min(19, cellW / 2 - 2)
  const pos = (no) => {
    const i = no - 1
    return { x: 12 + cellW * ((i % COLS) + 0.5), y: BOARD_TOP + ROW_H * (Math.floor(i / COLS) + 0.5) }
  }
  return { r, pos }
}

function slots(width, k) {
  const gap = Math.min(52, (width - 24) / k)
  const r = Math.min(21, gap / 2 - 3)
  const x0 = width / 2 - (gap * (k - 1)) / 2
  return { r, x: (i) => x0 + gap * i }
}

export default function MemoryGame() {
  const scores = useGameScores('memory')
  const { begin, end } = scores
  const wrapRef = useRef(null)
  const canvasRef = useRef(null)
  const widthRef = useRef(600)
  const game = useRef(freshGame())
  const typed = useRef({ text: '', at: 0 })
  const [phase, setPhase] = useState('ready')
  const [result, setResult] = useState(null)

  const finish = useCallback((g) => {
    setResult({ score: g.score, level: g.level })
    setPhase('over')
    end(g.score)
  }, [end])

  const start = useCallback(() => {
    const g = freshGame()
    g.state = 'running'
    newRound(g)
    game.current = g
    typed.current = { text: '', at: 0 }
    setPhase('running')
    begin()
  }, [begin])

  const tryStart = () => {
    const g = game.current
    if (g.state === 'running') return
    if (g.state === 'over' && performance.now() - g.overAt < 600) return
    start()
  }

  // 키보드: 숫자를 치면 그 번호를 고름 (5~9 는 바로, 1~4 는 다음 숫자나 Enter·잠깐 기다리면)
  const onKey = (e) => {
    const g = game.current
    if (e.code === 'Space' || (e.code === 'Enter' && g.state !== 'running')) {
      e.preventDefault()
      if (!e.repeat) tryStart()
      return
    }
    if (g.state !== 'running' || g.phase !== 'input') return
    const t = typed.current
    if (/^[0-9]$/.test(e.key)) {
      e.preventDefault()
      t.text += e.key
      t.at = performance.now()
      const n = Number(t.text)
      if (t.text.length === 2 || n >= 5) {
        t.text = ''
        if (n >= 1 && n <= 45) choose(g, n, widthRef.current)
      }
    } else if (e.code === 'Enter' || e.code === 'NumpadEnter') {
      e.preventDefault()
      flushTyped(g)
    } else if (e.code === 'Backspace') {
      e.preventDefault()
      t.text = ''
    }
  }

  const flushTyped = (g) => {
    const t = typed.current
    const n = Number(t.text)
    t.text = ''
    if (n >= 1 && n <= 45) choose(g, n, widthRef.current)
  }

  const onPointer = (e) => {
    e.currentTarget.focus()
    const g = game.current
    if (g.state !== 'running') { tryStart(); return }
    if (g.phase !== 'input') return
    const rect = e.currentTarget.getBoundingClientRect()
    const x = e.clientX - rect.left
    const y = e.clientY - rect.top
    const { r, pos } = board(widthRef.current)
    for (let no = 1; no <= 45; no++) {
      const p = pos(no)
      if ((p.x - x) ** 2 + (p.y - y) ** 2 <= (r + 4) ** 2) { choose(g, no, widthRef.current); return }
    }
  }

  useEffect(() => {
    const { ctx, size, stop } = fitCanvas(canvasRef.current, wrapRef.current, H)
    let raf
    let prev = performance.now()
    const frame = (now) => {
      const dt = Math.min(0.05, (now - prev) / 1000)
      prev = now
      widthRef.current = size.width
      const g = game.current
      if (g.state === 'running') {
        // 1~4 를 치고 잠깐 멈추면 그 한 자리 번호로
        const t = typed.current
        if (t.text && now - t.at > 700) flushTyped(g)
        step(g, dt)
      }
      if (g.state === 'dead') {
        g.state = 'over'
        g.overAt = now
        g.quip = pick(QUIPS)
        finish(g)
      }
      draw(ctx, g, size.width, typed.current.text)
      raf = requestAnimationFrame(frame)
    }
    raf = requestAnimationFrame(frame)
    return () => { cancelAnimationFrame(raf); stop() }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [finish])

  return (
    <section className="section" id="memory">
      <div className="container">
        <div className="section-head">
          <h2 className="display-sm">번호 기억</h2>
          <p>
            추첨기가 공을 하나씩 뽑아 보여 줍니다. 공이 숨겨지면 아래 1~45 번호판에서 <b>뽑힌 번호를 모두</b> 찾아 누르세요 (순서는 상관없어요).
            틀린 번호를 누르거나 시간 안에 다 못 찾으면 목숨이 하나 줄어요 (목숨 {LIVES}개).
            마우스·손가락으로 누르거나 숫자 키로 입력합니다. 다 맞힐수록 공이 늘고(최대 {MAX_PICK}개) 보여 주는 시간이 짧아져요.
          </p>
        </div>

        <div className="runner-layout">
          <div className="runner-card">
            <div className="runner-stage" ref={wrapRef} tabIndex={0}
                 onKeyDown={onKey}
                 onPointerDown={onPointer}
                 role="application" aria-label="번호 기억 게임. 뽑힌 번호를 기억했다가 번호판에서 누르거나 숫자 키로 입력">
              <canvas ref={canvasRef} />
            </div>
            <GameFoot phase={phase} result={result} scores={scores} runningText="기억하는 중…"
                      onStart={() => { wrapRef.current.focus(); start() }} />
          </div>
          <GameRanking title="기억 1등" scores={scores} />
        </div>
      </div>
    </section>
  )
}

// ----- 게임 계산 -----
function choose(g, no, width) {
  if (g.phase !== 'input' || g.hit.has(no) || g.wrong.has(no)) return
  const { pos } = board(width)
  const p = pos(no)
  if (g.drawn.includes(no)) {
    g.hit.add(no)
    g.score += POINT
    g.found++
    g.pops.push({ x: p.x, y: p.y - 14, text: `+${POINT}`, color: '#05b169', t: 0 })
    if (g.hit.size === g.drawn.length) {
      const bonus = g.mistakes === 0 ? PERFECT * g.drawn.length : 0
      g.score += bonus
      endRound(g, bonus ? 'perfect' : 'clear', bonus)
    }
  } else {
    g.wrong.add(no)
    g.mistakes++
    g.lives--
    g.shake = 0.25
    g.pops.push({ x: p.x, y: p.y - 14, text: `${no}번 아님`, color: '#cf202f', t: 0 })
    if (g.lives <= 0) endRound(g, 'dead', 0)
  }
}

function endRound(g, outcome, bonus) {
  g.phase = 'result'
  g.phaseT = 0
  g.outcome = outcome
  g.bonus = bonus
  g.rounds++
}

function step(g, dt) {
  g.phaseT += dt
  const k = g.drawn.length
  if (g.phase === 'show') {
    if (g.phaseT >= showGap(g.level) * k + HOLD) {
      g.phase = 'input'
      g.phaseT = 0
      g.timeLeft = inputTime(k)
    }
  } else if (g.phase === 'input') {
    g.timeLeft -= dt
    if (g.timeLeft <= 0) {
      g.timeLeft = 0
      g.lives--
      g.shake = 0.25
      endRound(g, g.lives <= 0 ? 'dead' : 'timeout', 0)
    }
  } else if (g.phase === 'result') {
    if (g.phaseT >= RESULT) {
      if (g.lives <= 0) { g.state = 'dead'; return }
      if (g.outcome === 'perfect' || g.outcome === 'clear') g.level++
      newRound(g)
    }
  }
  for (const p of g.pops) p.t += dt
  g.pops = g.pops.filter((p) => p.t < 0.9)
  g.shake = Math.max(0, g.shake - dt)
}

// ----- 그리기 -----
function draw(ctx, g, width, typedText) {
  ctx.save()
  if (g.shake > 0) ctx.translate((Math.random() - 0.5) * 8 * g.shake * 4, 0)
  ctx.clearRect(-10, 0, width + 20, H)
  const sky = ctx.createLinearGradient(0, 0, 0, H)
  sky.addColorStop(0, '#f4f7ff')
  sky.addColorStop(1, '#ffffff')
  ctx.fillStyle = sky
  ctx.fillRect(-10, 0, width + 20, H)

  const running = g.state === 'running'
  const k = g.drawn.length

  // 뽑힌 공 자리 (위)
  if (running) {
    const s = slots(width, k)
    const shown = g.phase === 'show' ? Math.min(k, Math.floor(g.phaseT / showGap(g.level)) + 1) : k
    for (let i = 0; i < k; i++) {
      const no = g.drawn[i]
      const x = s.x(i)
      const reveal = (g.phase === 'show' && i < shown) || g.hit.has(no) || g.phase === 'result'
      if (reveal) {
        // 막 뽑힌 공은 살짝 튀어 오름
        let dy = 0
        if (g.phase === 'show') {
          const age = g.phaseT - i * showGap(g.level)
          if (age < 0.25) dy = -10 * (1 - age / 0.25)
        }
        ctx.globalAlpha = g.phase === 'result' && !g.hit.has(no) ? 0.55 : 1
        drawBall(ctx, x, SLOT_Y + dy, s.r, no)
        ctx.globalAlpha = 1
        if (g.phase === 'result' && !g.hit.has(no)) {
          ctx.strokeStyle = '#cf202f'
          ctx.lineWidth = 2
          ctx.beginPath(); ctx.arc(x, SLOT_Y, s.r + 3, 0, Math.PI * 2); ctx.stroke()
        }
      } else {
        ctx.fillStyle = '#e6e9f0'
        ctx.beginPath(); ctx.arc(x, SLOT_Y, s.r, 0, Math.PI * 2); ctx.fill()
        ctx.fillStyle = '#8a919e'
        ctx.font = `700 ${Math.round(s.r * 0.8)}px sans-serif`
        ctx.textAlign = 'center'
        ctx.textBaseline = 'middle'
        ctx.fillText('?', x, SLOT_Y + 1)
      }
    }
  }

  // 1~45 번호판
  const { r, pos } = board(width)
  const boardOn = running && g.phase === 'input'
  ctx.globalAlpha = boardOn ? 1 : 0.35
  for (let no = 1; no <= 45; no++) {
    const p = pos(no)
    if (g.hit.has(no) && running) {
      drawBall(ctx, p.x, p.y, r, no)
    } else if (g.wrong.has(no) && running) {
      ctx.fillStyle = '#fde8ea'
      ctx.beginPath(); ctx.arc(p.x, p.y, r, 0, Math.PI * 2); ctx.fill()
      ctx.strokeStyle = '#cf202f'
      ctx.lineWidth = 2
      ctx.beginPath(); ctx.moveTo(p.x - r * 0.5, p.y - r * 0.5); ctx.lineTo(p.x + r * 0.5, p.y + r * 0.5)
      ctx.moveTo(p.x + r * 0.5, p.y - r * 0.5); ctx.lineTo(p.x - r * 0.5, p.y + r * 0.5); ctx.stroke()
    } else {
      ctx.fillStyle = '#ffffff'
      ctx.strokeStyle = '#d5d9e2'
      ctx.lineWidth = 1
      ctx.beginPath(); ctx.arc(p.x, p.y, r, 0, Math.PI * 2); ctx.fill(); ctx.stroke()
      ctx.fillStyle = '#0a0b0d'
      ctx.font = `600 ${Math.round(r * 0.75)}px "JetBrains Mono", monospace`
      ctx.textAlign = 'center'
      ctx.textBaseline = 'middle'
      ctx.fillText(String(no), p.x, p.y + 1)
    }
  }
  ctx.globalAlpha = 1

  // 점수 팝업
  ctx.textAlign = 'center'
  ctx.textBaseline = 'alphabetic'
  ctx.font = '800 15px sans-serif'
  for (const p of g.pops) {
    ctx.globalAlpha = Math.max(0, 1 - p.t / 0.9)
    ctx.fillStyle = p.color
    ctx.fillText(p.text, Math.max(40, Math.min(width - 40, p.x)), p.y - p.t * 40)
  }
  ctx.globalAlpha = 1

  // 점수·레벨·목숨
  ctx.textAlign = 'right'
  ctx.fillStyle = '#0a0b0d'
  ctx.font = '600 16px "JetBrains Mono", monospace'
  ctx.fillText(String(g.score).padStart(5, '0'), width - 16, 28)
  if (g.state !== 'ready') {
    ctx.textAlign = 'left'
    ctx.fillStyle = '#0052ff'
    ctx.font = '700 13px "JetBrains Mono", monospace'
    ctx.fillText(`LV ${g.level}`, 16, 28)
    ctx.fillStyle = '#cf202f'
    ctx.font = '14px sans-serif'
    ctx.fillText('♥'.repeat(Math.max(0, g.lives)) + '♡'.repeat(LIVES - Math.max(0, g.lives)), 16, 50)
  }

  // 진행 안내 (가운데 위) + 남은 시간 막대
  if (running) {
    ctx.textAlign = 'center'
    if (g.phase === 'show') {
      ctx.fillStyle = '#0a0b0d'
      fitText(ctx, `추첨 중… 번호 ${k}개를 기억하세요`, width, 34, 800, 16)
    } else if (g.phase === 'input') {
      ctx.fillStyle = '#0a0b0d'
      fitText(ctx, typedText ? `입력: ${typedText}_` : `찾으세요! ${g.hit.size} / ${k}`, width, 34, 800, 16)
      const total = inputTime(k)
      const bw = Math.min(220, width - 140)
      const bx = width / 2 - bw / 2
      ctx.fillStyle = '#e6e9f0'
      ctx.beginPath(); ctx.roundRect(bx, 46, bw, 6, 3); ctx.fill()
      const frac = Math.max(0, g.timeLeft / total)
      ctx.fillStyle = frac < 0.3 ? '#cf202f' : '#0052ff'
      ctx.beginPath(); ctx.roundRect(bx, 46, bw * frac, 6, 3); ctx.fill()
    } else if (g.phase === 'result') {
      const text = {
        perfect: `완벽! 보너스 +${g.bonus}`,
        clear: '다 찾았어요! 다음 레벨',
        timeout: '시간 초과! 빨간 테두리가 놓친 번호',
        dead: '목숨을 다 썼어요',
      }[g.outcome]
      ctx.fillStyle = g.outcome === 'perfect' || g.outcome === 'clear' ? '#05b169' : '#cf202f'
      fitText(ctx, text, width, 40, 800, 17)
    }
  }

  // 시작·끝 화면
  ctx.textAlign = 'center'
  if (g.state === 'ready') {
    ctx.fillStyle = 'rgba(255, 255, 255, 0.7)'
    ctx.fillRect(-10, 60, width + 20, H - 60)
    ctx.fillStyle = '#0a0b0d'
    fitText(ctx, '뽑힌 번호를 기억하라!', width, 200, 800, 22)
    ctx.fillStyle = '#5b616e'
    fitText(ctx, '번호판을 누르거나 숫자 키로 입력 · Space로 시작', width, 230, 500, 14)
    fitText(ctx, '당첨 번호는 못 맞혀도, 뽑힌 번호는 다 맞힌다', width, 256, 500, 14)
  } else if (g.state === 'over') {
    ctx.fillStyle = 'rgba(255, 255, 255, 0.85)'
    ctx.fillRect(-10, 0, width + 20, H)
    ctx.fillStyle = '#cf202f'
    ctx.font = '800 28px sans-serif'
    ctx.fillText('게임 끝!', width / 2, 150)
    ctx.fillStyle = '#0a0b0d'
    fitText(ctx, `번호 ${g.found}개를 기억해 냈어요`, width, 186, 700, 17)
    fitText(ctx, g.quip, width, 214, 500, 15)
    ctx.fillStyle = '#5b616e'
    fitText(ctx, 'Space · Enter · 화면 터치로 다시 하기', width, 242, 500, 13)
  }
  ctx.textAlign = 'left'
  ctx.restore()
}
