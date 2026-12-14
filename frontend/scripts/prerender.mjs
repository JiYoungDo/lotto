// 빌드된 index.html 에 가이드 본문을 미리 채운 파일을 만든다 (결과: prerender/*.html).
// 서버(GuidePageController)가 /guide, /guide/글이름 요청에 이 파일을 내려준다.
import { mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'

const shell = readFileSync('dist/index.html', 'utf8')
const { pages } = await import(pathToFileURL(process.cwd() + '/ssr-out/prerender.js').href)

const esc = (t) => t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')

rmSync('prerender', { recursive: true, force: true })
mkdirSync('prerender', { recursive: true })
let count = 0
for (const p of pages()) {
  let html = shell
  html = html.replace(/<title>.*?<\/title>/s, `<title>${esc(p.title)}</title>`)
  const desc = `<meta name="description" content="${esc(p.description || '')}" />`
  html = /<meta\s+name="description"[^>]*>/.test(html)
    ? html.replace(/<meta\s+name="description"[^>]*>/, desc)
    : html.replace('</head>', `${desc}</head>`)
  html = html.replace('</head>', `<link rel="canonical" href="https://lottoyeonguso.kr${p.url}" /></head>`)
  if (!html.includes('<div id="root"></div>')) throw new Error('index.html 에서 #root 를 찾지 못했습니다')
  html = html.replace('<div id="root"></div>', `<div id="root">${p.html}</div>`)
  writeFileSync(`prerender/${p.file}.html`, html)
  count += 1
}
rmSync('ssr-out', { recursive: true, force: true })
console.log(`prerender: ${count}개 페이지 생성`)
