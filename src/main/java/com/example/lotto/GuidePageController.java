package com.example.lotto;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * /guide, /guide/글이름 의 검색·광고 로봇용 HTML.
 *
 * React 화면은 자바스크립트가 돌아야 글이 그려져서, 로봇이 빈 화면으로 볼 수 있다.
 * 그래서 빌드할 때 가이드 본문을 미리 채운 HTML(prerender/guide-*.html)을 만들어 두고, 서버가 그대로 내려준다.
 * 사람이 열면 React 가 뜨면서 #root 안을 자기 화면으로 바꾼다.
 * 미리 만든 파일이 없으면(개발·테스트, 없는 글 이름) 예전처럼 빈 index.html 을 내려준다.
 */
@Controller
public class GuidePageController {

    private static final String EMPTY_SHELL = "<!doctype html><html lang=\"ko\"><head><meta charset=\"UTF-8\" />"
            + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />"
            + "<title>로또 연구소</title></head><body><div id=\"root\"></div></body></html>";

    @GetMapping(value = "/guide", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> index() {
        return ResponseEntity.ok(read("prerender/guide-index.html"));
    }

    @GetMapping(value = "/guide/{slug:[a-z0-9-]+}", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> article(@PathVariable String slug) {
        return ResponseEntity.ok(read("prerender/guide-" + slug + ".html"));
    }

    private static String read(String path) {
        String html = load(path);
        if (html == null) html = load("static/index.html");
        return html != null ? html : EMPTY_SHELL;
    }

    private static String load(String path) {
        ClassPathResource res = new ClassPathResource(path);
        if (!res.exists()) return null;
        try (InputStream in = res.getInputStream()) {
            return StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
