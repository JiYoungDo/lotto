package com.example.lotto;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 가설 요청 게시판: 회원은 메모를 붙이고, 관리자는 만든 요청을 '개발 완료'로 표시한다. */
@Service
public class HypothesisRequestService {

    public static final int MAX_TITLE = 40;
    public static final int MAX_LENGTH = 500;
    public static final int MAX_OPEN_PER_MEMBER = 5;      // 한 회원이 동시에 걸어 둘 수 있는 (아직 개발 전) 요청 수
    public static final int MAX_NOTE = 100;
    private static final long MIN_INTERVAL_MS = 10_000;  // 같은 회원은 10초에 한 번만 (도배 방지)
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final HypothesisRequestRepository repo;
    private final MemberService memberService;
    private final Map<String, Long> lastWriteAt = new ConcurrentHashMap<>();

    public HypothesisRequestService(HypothesisRequestRepository repo, MemberService memberService) {
        this.repo = repo;
        this.memberService = memberService;
    }

    /** 개발 전 요청(최신순) → 개발 완료 요청(최근 완료순). viewer는 로그인 아이디(없으면 null), 내 메모 표시용 */
    public List<Map<String, Object>> list(String viewer) {
        List<HypothesisRequest> all = new ArrayList<>(repo.findTop200ByOrderByIdDesc());
        all.sort(Comparator.comparing(HypothesisRequest::isDone)
                .thenComparing(r -> r.isDone() ? r.getDoneAt() : r.getCreatedAt(), Comparator.reverseOrder()));
        Map<String, String> names = memberService.nicknames(all.stream().map(HypothesisRequest::getAuthor).distinct().toList());
        return all.stream().map(r -> dto(r, names, viewer)).toList();
    }

    @Transactional
    public synchronized Map<String, Object> write(String author, boolean admin, String title, String content) {
        String t = title == null ? "" : title.strip();
        String c = content == null ? "" : content.strip();
        if (t.isEmpty()) throw new IllegalArgumentException("제목을 입력하세요.");
        if (c.isEmpty()) throw new IllegalArgumentException("어떤 방식으로 번호를 뽑고 싶은지 적어 주세요.");
        if (t.length() > MAX_TITLE) throw new IllegalArgumentException("제목은 " + MAX_TITLE + "자까지 쓸 수 있습니다.");
        if (c.length() > MAX_LENGTH) throw new IllegalArgumentException("내용은 " + MAX_LENGTH + "자까지 쓸 수 있습니다.");
        if (!admin && repo.countByAuthorAndDoneAtIsNull(author) >= MAX_OPEN_PER_MEMBER) {
            throw new IllegalArgumentException("아직 개발 전인 요청은 " + MAX_OPEN_PER_MEMBER + "개까지 붙일 수 있어요. 기존 메모를 정리한 뒤 다시 시도하세요.");
        }
        long now = System.currentTimeMillis();
        Long last = lastWriteAt.get(author);
        if (!admin && last != null && now - last < MIN_INTERVAL_MS) {
            throw new IllegalArgumentException("너무 빨리 쓰고 있어요. 잠시 후 다시 시도하세요.");
        }
        lastWriteAt.put(author, now);
        HypothesisRequest saved = repo.save(new HypothesisRequest(author, t, c));
        return dto(saved, memberService.nicknames(List.of(author)), author);
    }

    /** 본인 요청(개발 완료 전) 또는 관리자만 삭제 */
    @Transactional
    public void delete(Long id, String actor, boolean admin) {
        HypothesisRequest r = find(id);
        if (!admin) {
            if (!r.getAuthor().equals(actor)) throw new SecurityException("본인 요청만 지울 수 있습니다.");
            if (r.isDone()) throw new IllegalArgumentException("개발이 끝난 요청은 기록으로 남겨 둡니다.");
        }
        repo.delete(r);
    }

    /** 관리자: 개발 완료로 표시하거나(done=true) 되돌린다 */
    @Transactional
    public Map<String, Object> setDone(Long id, boolean done, String note, String viewer) {
        HypothesisRequest r = find(id);
        if (done) {
            String n = note == null ? "" : note.strip();
            if (n.length() > MAX_NOTE) throw new IllegalArgumentException("한마디는 " + MAX_NOTE + "자까지 쓸 수 있습니다.");
            r.markDone(n.isEmpty() ? null : n);
        } else {
            r.reopen();
        }
        return dto(r, memberService.nicknames(List.of(r.getAuthor())), viewer);
    }

    /** 탈퇴하는 회원의 요청을 모두 삭제 */
    @Transactional
    public void deleteAllBy(String author) {
        repo.deleteAll(repo.findByAuthor(author));
    }

    private HypothesisRequest find(Long id) {
        return repo.findById(id).orElseThrow(() -> new NoSuchElementException("이미 지워진 요청입니다."));
    }

    /** 공개 응답: 로그인 아이디는 내보내지 않고 닉네임만 */
    private static Map<String, Object> dto(HypothesisRequest r, Map<String, String> names, String viewer) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("nickname", names.getOrDefault(r.getAuthor(), MemberService.GONE));
        m.put("mine", viewer != null && viewer.equals(r.getAuthor()));
        m.put("title", r.getTitle());
        m.put("content", r.getContent());
        m.put("createdAt", r.getCreatedAt().format(DT));
        m.put("done", r.isDone());
        m.put("doneAt", r.isDone() ? r.getDoneAt().format(DT) : null);
        m.put("doneNote", r.getDoneNote());
        return m;
    }
}
