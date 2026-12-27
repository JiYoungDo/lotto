package com.example.lotto;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 고정 번호 (로그인한 회원 본인만): 매주 같은 번호 등록·삭제, 회차마다 구매 여부 확인 */
@RestController
@RequestMapping("/api/my/fixed")
public class FixedController {

    private final FixedService fixed;

    public FixedController(FixedService fixed) {
        this.fixed = fixed;
    }

    public record MemoRequest(String memo) {}
    public record AnswerRequest(Boolean purchased) {}

    @GetMapping
    public Map<String, Object> status(Authentication auth) {
        return fixed.status(auth.getName());
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> add(@RequestBody FixedService.AddRequest req, Authentication auth) {
        return ResponseEntity.status(201).body(fixed.add(auth.getName(), req));
    }

    @PatchMapping("/{id}")
    public Map<String, Object> memo(@PathVariable Long id, @RequestBody MemoRequest req, Authentication auth) {
        fixed.updateMemo(auth.getName(), id, req.memo());
        return Map.of("message", "메모를 저장했습니다.");
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id, Authentication auth) {
        fixed.delete(auth.getName(), id);
        return Map.of("message", "고정 번호를 지웠습니다. 선점도 풀렸어요.");
    }

    /** round회도 고정 번호로 샀는지 답하기 */
    @PostMapping("/rounds/{round}")
    public Map<String, Object> answer(@PathVariable int round, @RequestBody AnswerRequest req, Authentication auth) {
        if (req == null || req.purchased() == null) throw new IllegalArgumentException("샀는지 여부를 골라 주세요.");
        return fixed.answer(auth.getName(), round, req.purchased());
    }
}
