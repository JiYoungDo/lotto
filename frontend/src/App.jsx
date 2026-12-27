import { Routes, Route, Navigate, matchPath } from 'react-router-dom'
import Layout from './components/Layout.jsx'
import { lazyPage } from './lazyPage.jsx'

// 화면마다 파일을 나눠, 여는 화면의 코드만 내려받는다
const Draws = lazyPage(() => import('./pages/Draws.jsx'))
const Analysis = lazyPage(() => import('./pages/Analysis.jsx'))
const Admin = lazyPage(() => import('./pages/Admin.jsx'))
const Login = lazyPage(() => import('./pages/Login.jsx'))
const SignUp = lazyPage(() => import('./pages/SignUp.jsx'))
const Community = lazyPage(() => import('./pages/Community.jsx'))
const Account = lazyPage(() => import('./pages/Account.jsx'))
const MyPage = lazyPage(() => import('./pages/MyPage.jsx'))
const Privacy = lazyPage(() => import('./pages/Legal.jsx'), 'Privacy')
const Terms = lazyPage(() => import('./pages/Legal.jsx'), 'Terms')
const GuideIndex = lazyPage(() => import('./pages/Guide.jsx'), 'GuideIndex')
const GuideArticle = lazyPage(() => import('./pages/Guide.jsx'), 'GuideArticle')
const DrawDetail = lazyPage(() => import('./pages/DrawDetail.jsx'))
const Try = lazyPage(() => import('./pages/Try.jsx'))
const FixedNumbers = lazyPage(() => import('./pages/FixedNumbers.jsx'))

const PAGES = [
  ['/draws', Draws],
  ['/draw/:round', DrawDetail],
  ['/analysis', Analysis],
  ['/try', Try],
  ['/admin', Admin],
  ['/login', Login],
  ['/signup', SignUp],
  ['/community', Community],
  ['/account', Account],
  ['/mypage', MyPage],
  ['/fixed', FixedNumbers],
  ['/terms', Terms],
  ['/privacy', Privacy],
  ['/guide', GuideIndex],
  ['/guide/:slug', GuideArticle],
]

/** 이 주소의 화면 파일을 미리 받는다 (첫 화면용) */
export function preloadPage(pathname) {
  const path = pathname === '/' ? '/draws' : pathname
  const found = PAGES.find(([pattern]) => matchPath(pattern, path))
  return found ? found[1].preload() : Promise.resolve()
}

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<Navigate to="/draws" replace />} />
        {PAGES.map(([path, Page]) => <Route key={path} path={path} element={<Page />} />)}
      </Route>
    </Routes>
  )
}
