// 빌드할 때만 쓰는 파일 (브라우저에서는 쓰이지 않습니다).
// 가이드 목록과 가이드 글을 서버에서 미리 HTML 로 만들어 둡니다. 검색·광고 로봇이 자바스크립트 없이도 글을 읽을 수 있게 하기 위해서입니다.
import { renderToString } from 'react-dom/server'
import { StaticRouter } from 'react-router-dom'
import { Route, Routes } from 'react-router-dom'
import { GuideArticle, GuideIndex } from './pages/Guide.jsx'
import { GUIDES } from './guides.jsx'

const INDEX_DESC = '로또 연구소 사용법, 중심 번호 가설, 당첨 확률, 가설 검증 방법을 정리한 가이드 글 모음입니다.'

function App({ url }) {
  return (
    <StaticRouter location={url}>
      <Routes>
        <Route path="/guide" element={<GuideIndex />} />
        <Route path="/guide/:slug" element={<GuideArticle />} />
      </Routes>
    </StaticRouter>
  )
}

/** 만들 페이지 목록: 파일 이름, 주소, 제목, 설명, 본문 HTML */
export function pages() {
  const list = [{ file: 'guide-index', url: '/guide', title: '가이드 · 로또 연구소', description: INDEX_DESC }]
  for (const g of GUIDES) {
    list.push({ file: `guide-${g.slug}`, url: `/guide/${g.slug}`, title: `${g.title} · 로또 연구소`, description: g.summary })
  }
  return list.map((p) => ({ ...p, html: renderToString(<App url={p.url} />) }))
}
