// 고정 번호가 바뀌거나 회차 확인에 답하면 다른 화면(마이페이지, 상단 질문 배너)도 다시 불러오도록 알림
const EVENT = 'lotto:fixed-changed'

export const notifyFixedChanged = () => window.dispatchEvent(new Event(EVENT))

export function onFixedChanged(fn) {
  window.addEventListener(EVENT, fn)
  return () => window.removeEventListener(EVENT, fn)
}
