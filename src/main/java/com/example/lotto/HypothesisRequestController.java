package com.example.lotto;

import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 가설 요청 게시판: 읽기는 누구나, 메모 붙이기·지우기는 로그인한 회원, 개발 완료 표시는 관리자 */
@RestController
public class HypothesisRequestController {

    private final HypothesisRequestService requests;

    public HypothesisRequestController(HypothesisRequestService requests) {
        this.requests = requests;
    }

    public record WriteRequest(String title, String content) {}
    public record DoneRequest(Boolean done, String note) {}

    @GetMapping("/api/requests")
    public Map<String, Object> list(Authentication auth) {
        String viewer = auth == null || auth instanceof AnonymousAuthenticationToken ? null : auth.getName();
        return Map.of("requests", requests.list(viewer),
                "maxTitle", HypothesisRequestService.MAX_TITLE,
                "maxLength", HypothesisRequestService.MAX_LENGTH,
                "maxOpen", HypothesisRequestService.MAX_OPEN_PER_MEMBER);
    }

    @PostMapping("/api/requests")
    public ResponseEntity<Map<String, Object>> write(@RequestBody WriteRequest req, Authentication auth) {
        return ResponseEntity.status(201).body(requests.write(auth.getName(), AuthController.isAdmin(auth), req.title(), req.content()));
    }

    @DeleteMapping("/api/requests/{id}")
    public Map<String, Object> delete(@PathVariable Long id, Authentication auth) {
        requests.delete(id, auth.getName(), AuthController.isAdmin(auth));
        return Map.of("message", "요청을 지웠습니다.");
    }

    // ----- 관리자 -----

    @PatchMapping("/api/admin/requests/{id}")
    public Map<String, Object> setDone(@PathVariable Long id, @RequestBody DoneRequest req, Authentication auth) {
        return requests.setDone(id, Boolean.TRUE.equals(req.done()), req.note(), auth.getName());
    }
}
