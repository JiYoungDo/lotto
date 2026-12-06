import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

const INTERVAL = 6000

// 메인 히어로 왼쪽 광고판: 회차 소개와 '완전 무료' 홍보 문구를 일정 시간마다 바꿔 보여 줌
export default function HeroBillboard({ loggedIn, error }) {
  const startHref = loggedIn ? '/mypage#make' : '/try'
  const slides = [
    {
      badge: '회차 데이터',
      title: <>이번 회차<br />번호 현황</>,
      heading: true,
      lead: '최신 당첨 번호와, 다음 회차에서 가설별로 아직 남아 있는 조합을 확인하세요. 쌓인 데이터로 가설이 맞았는지는 가설 분석에서 볼 수 있습니다.',
      actions: [
        loggedIn
          ? { to: '/mypage#make', label: '내 번호 만들기', primary: true }
          : { to: '/try', label: '가입 없이 번호 만들어 보기', primary: true },
        { to: '/analysis', label: '가설 분석 보기' },
      ],
    },
    {
      badge: '100% 무료',
      free: true,
      title: <>처음부터 끝까지<br /><span className="billboard-accent">완전 무료</span></>,
      lead: '로또 연구소에는 가입비도, 이용료도, 유료 회원도 없습니다. 번호 만들기, 가설 분석, 알림, 미니 게임까지 전부 무료로 쓰세요.',
      actions: [
        { to: startHref, label: '무료로 시작하기', primary: true },
        ...(loggedIn ? [] : [{ to: '/signup', label: '무료 회원가입' }]),
      ],
    },
    {
      badge: '유료 추천 없음',
      free: true,
      title: <>번호를<br /><span className="billboard-accent">팔지 않습니다</span></>,
      lead: '돈을 받고 번호를 추천하거나 당첨을 약속하지 않아요. 직접 가설을 세우고, 기록하고, 맞았는지 확인하는 도구를 무료로 드립니다.',
      actions: [
        { to: '/analysis', label: '가설 분석 보기', primary: true },
        { to: '/guide', label: '이용 방법 보기' },
      ],
    },
  ]

  const [index, setIndex] = useState(0)
  const [hovered, setHovered] = useState(false)
  const [paused, setPaused] = useState(() =>
    typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches)

  useEffect(() => {
    if (paused || hovered) return
    const id = setTimeout(() => setIndex((i) => (i + 1) % slides.length), INTERVAL)
    return () => clearTimeout(id)
  }, [index, paused, hovered, slides.length])

  return (
    <div
      className="billboard"
      role="region"
      aria-roledescription="carousel"
      aria-label="사이트 소개"
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      onFocus={() => setHovered(true)}
      onBlur={(e) => { if (!e.currentTarget.contains(e.relatedTarget)) setHovered(false) }}
    >
      <div className="billboard-stage">
        {slides.map((s, i) => {
          const active = i === index
          const Title = s.heading ? 'h1' : 'p'
          return (
            <div
              key={i}
              className={`billboard-slide${active ? ' is-active' : ''}`}
              aria-hidden={!active}
              inert={!active}
              role="group"
              aria-roledescription="slide"
              aria-label={`${i + 1} / ${slides.length}`}
            >
              <span className={`badge ${s.free ? 'badge-free' : 'badge-dark'}`}>{s.badge}</span>
              <Title className="display-mega billboard-title">{s.title}</Title>
              <p className="lead">{s.lead}</p>
              <div className="hero-actions">
                {s.actions.map((a) => (
                  <Link key={a.label} className={`btn btn-lg ${a.primary ? 'btn-primary' : 'btn-outline-dark'}`} to={a.to}>{a.label}</Link>
                ))}
              </div>
            </div>
          )
        })}
      </div>

      <div className="billboard-controls">
        {slides.map((s, i) => (
          <button
            key={i}
            type="button"
            className={`billboard-dot${i === index ? ' is-active' : ''}`}
            aria-label={`${i + 1}번째 소개: ${s.badge}`}
            aria-current={i === index}
            onClick={() => setIndex(i)}
          >
            {i === index && !paused && !hovered && <span className="billboard-progress" style={{ animationDuration: `${INTERVAL}ms` }} />}
          </button>
        ))}
        <button type="button" className="billboard-pause" onClick={() => setPaused((p) => !p)}
          aria-label={paused ? '자동 넘김 켜기' : '자동 넘김 멈추기'}>
          {paused ? '▶' : '❚❚'}
        </button>
      </div>

      {error && <p className="notice">서버에 연결하지 못했어요: {error}</p>}
    </div>
  )
}
