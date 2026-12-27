import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import './app.css'
import './pwa.js'
import App, { preloadPage } from './App.jsx'
import AuthProvider from './components/AuthProvider.jsx'
import NotificationProvider from './components/NotificationProvider.jsx'

const start = () => createRoot(document.getElementById('root')).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <NotificationProvider>
          <App />
        </NotificationProvider>
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
)

// 첫 화면의 파일을 받은 뒤에 그린다. 먼저 그리면 서버가 미리 채워 둔 본문(가이드, 회차)이 지워져 깜빡인다.
// 받지 못해도 그려서 안내(PageError)를 보여 준다
preloadPage(window.location.pathname).then(start, start)

// 홈 화면 설치(PWA)용 서비스 워커. 운영 빌드에서만 등록한다 (개발 중 캐시가 헷갈리지 않게).
if ('serviceWorker' in navigator && import.meta.env.PROD) {
  window.addEventListener('load', () => { navigator.serviceWorker.register('/sw.js').catch(() => {}) })
}
