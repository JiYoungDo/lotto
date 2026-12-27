import { lazy, useState } from 'react'

// 화면(페이지) 하나를 별도 파일로 나눠, 그 화면을 열 때만 내려받게 한다.
//   const Login = lazyPage(() => import('./pages/Login.jsx'))
//   Login.preload() 로 미리 받아 두면 "불러오는 중" 없이 바로 그려진다.
export function lazyPage(load, name = 'default') {
  let loaded = null
  let promise = null
  const preload = () => {
    promise ??= load().then((m) => { clearReloaded(); loaded = m[name] }, (e) => {
      promise = null
      return reloadOnce(e)
    })
    return promise
  }
  const Lazy = lazy(() => preload().then(() => ({ default: loaded })))

  function Page() {
    // 처음 그릴 때 정한 것을 계속 쓴다. 중간에 바꾸면 화면이 새로 만들어져 입력하던 내용이 사라진다
    const [View] = useState(() => loaded || Lazy)
    return <View />
  }
  Page.preload = preload
  return Page
}

// 새 버전을 배포하면 화면 파일 이름이 바뀌어, 예전부터 열려 있던 탭은 파일을 못 찾는다.
// 이때 한 번만 새로고침해 새 버전을 받는다. 그래도 안 되거나 인터넷이 끊겼으면 오류를 넘겨 PageError 안내가 보이게 한다.
// 표시(KEY)는 화면 파일을 제대로 받았을 때만 지운다. 실패했을 때 지우면 새로고침이 끝없이 반복된다.
const KEY = 'lotto-page-reload'

function reloadOnce(error) {
  if (!navigator.onLine || !markReloaded()) throw error
  window.location.reload()
  return new Promise(() => {})   // 새로고침될 때까지 기다림
}

/** 이번에 처음 새로고침하는 것이면 true. 저장소를 못 쓰면 반복을 막을 수 없으므로 false */
function markReloaded() {
  try {
    if (sessionStorage.getItem(KEY)) return false
    sessionStorage.setItem(KEY, '1')
    return true
  } catch {
    return false
  }
}

function clearReloaded() {
  try { sessionStorage.removeItem(KEY) } catch { /* 저장소를 못 쓰는 브라우저 */ }
}
