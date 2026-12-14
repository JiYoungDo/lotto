import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

// 게시자 ID는 공개되는 값이다. 빌드 설정이 비어 있어도 ads.txt 와 소유권 meta 는 항상 만들어지도록 기본값을 둔다
// (광고 노출 여부는 src/ads.js 가 VITE_ADSENSE_CLIENT 로 따로 정한다)
const DEFAULT_CLIENT = 'ca-pub-9985773287738144'

// AdSense 게시자 ID가 있으면: 사이트 확인용 meta 태그를 넣고, 빌드 결과에 ads.txt 를 만든다
function adsense(client) {
  client = client || DEFAULT_CLIENT
  const ok = /^ca-pub-\d+$/.test(client)
  return {
    name: 'adsense',
    transformIndexHtml: () => (ok ? [{ tag: 'meta', attrs: { name: 'google-adsense-account', content: client }, injectTo: 'head' }] : []),
    generateBundle() {
      if (!ok) return
      const pub = client.replace(/^ca-/, '')
      this.emitFile({ type: 'asset', fileName: 'ads.txt', source: `google.com, ${pub}, DIRECT, f08c47fec0942fa0\n` })
    },
  }
}

// 개발 중: React(5173) → /api 요청을 Spring Boot(8080)로 전달
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  return {
    plugins: [react(), adsense(env.VITE_ADSENSE_CLIENT)],
    server: {
      proxy: {
        '/api': 'http://localhost:8080',
        '/h2-console': 'http://localhost:8080', // DB 웹 화면 (관리자 전용)
      },
    },
  }
})
