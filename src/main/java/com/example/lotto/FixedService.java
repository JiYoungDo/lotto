package com.example.lotto;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 고정 번호: 매주 같은 번호로 사는 회원이 조합을 등록해 두면 매 회차 그 조합을 선점한다.
 * 회차마다 "이번 회차도 고정 번호로 샀나요?"를 물어서, 샀다고 하면 그 회차 번호로 저장하고
 * 안 샀다고 하면 그 회차 선점을 풀어 준다.
 */
@Service
public class FixedService {

    public static final int MAX_FIXED = RewardService.BASE;   // 고정 번호는 기본 슬롯 안에서만 (매 회차 항상 선점할 수 있게)
    public static final String DEFAULT_MEMO = "고정 번호";
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final FixedSetRepository fixedSets;
    private final FixedCheckRepository checks;
    private final TicketRepository tickets;
    private final DrawRepository draws;
    private final MemberRepository members;
    private final TicketService ticketService;

    public FixedService(FixedSetRepository fixedSets, FixedCheckRepository checks, TicketRepository tickets,
                        DrawRepository draws, MemberRepository members, TicketService ticketService) {
        this.fixedSets = fixedSets;
        this.checks = checks;
        this.tickets = tickets;
        this.draws = draws;
        this.members = members;
        this.ticketService = ticketService;
    }

    public record AddRequest(List<Integer> numbers, String memo) {}

    private Long memberId(String username) {
        return members.findByUsername(username).orElseThrow(() -> new NoSuchElementException("회원을 찾을 수 없습니다.")).getId();
    }

    private int nextRound() {
        return draws.findTopByOrderByRoundDesc().map(d -> d.getRound() + 1).orElse(1);
    }

    private static String cleanMemo(String memo) {
        String m = memo == null ? null : memo.strip();
        if (m != null && m.length() > 50) throw new IllegalArgumentException("메모는 50자까지 쓸 수 있습니다.");
        return m == null || m.isEmpty() ? null : m;
    }

    // ---------- 조회 ----------

    /** 고정 번호 목록, 회차별 확인 질문, 지난 결과 */
    public Map<String, Object> status(String username) {
        Long mid = memberId(username);
        int next = nextRound();
        List<FixedSet> mine = fixedSets.findByMemberIdOrderByIdAsc(mid);
        Map<Integer, List<Integer>> drawn = new HashMap<>();
        for (Draw d : draws.findAllByOrderByRoundAsc()) drawn.put(d.getRound(), d.numbers());

        // 내 저장 번호를 조합별로: 고정 번호마다 산 회차와 결과
        Map<List<Integer>, List<Ticket>> byNumbers = new HashMap<>();
        for (Ticket t : tickets.findByMemberIdOrderByRoundDescIdAsc(mid)) byNumbers.computeIfAbsent(t.numbers(), k -> new ArrayList<>()).add(t);

        List<Map<String, Object>> sets = new ArrayList<>();
        for (FixedSet f : mine) {
            List<Map<String, Object>> history = new ArrayList<>();
            int best = -1, wins = 0, bought = 0;
            for (Ticket t : byNumbers.getOrDefault(f.numbers(), List.of())) {
                bought++;
                Map<String, Object> h = new LinkedHashMap<>();
                h.put("round", t.getRound());
                List<Integer> win = drawn.get(t.getRound());
                if (win != null) {
                    List<Integer> hit = t.numbers().stream().filter(win::contains).toList();
                    h.put("drawn", true);
                    h.put("matched", hit);
                    h.put("matchCount", hit.size());
                    h.put("rank", TicketService.rank(hit.size()));
                    best = Math.max(best, hit.size());
                    if (hit.size() >= 3) wins++;
                } else {
                    h.put("drawn", false);
                }
                history.add(h);
            }
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", f.getId());
            r.put("numbers", f.numbers());
            r.put("memo", f.getMemo());
            r.put("startRound", f.getStartRound());
            r.put("createdAt", f.getCreatedAt().format(DT));
            r.put("bought", bought);
            r.put("wins", wins);
            r.put("best", best < 0 ? null : best);
            r.put("history", history.size() > 12 ? history.subList(0, 12) : history);
            sets.add(r);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("nextRound", next);
        out.put("max", MAX_FIXED);
        out.put("sets", sets);
        out.put("prompts", prompts(mid, next, mine));
        out.put("checks", checks.findByMemberIdOrderByRoundDesc(mid).stream().limit(12)
                .map(c -> Map.<String, Object>of("round", c.getRound(), "purchased", c.isPurchased(), "at", c.getCreatedAt().format(DT)))
                .toList());
        out.put("reserved", ticketService.myReservedFixed(mid, next).size());   // 다음 회차에 선점 중인 줄 수
        return out;
    }

    /**
     * 답을 기다리는 회차: 다음 회차와, 아직 답하지 않은 바로 지난 회차(추첨 뒤에 늦게 들어온 경우).
     * 그 회차에 쓰는 고정 번호가 있고, 아직 답하지 않았고, 그 회차에 저장하지 않은 고정 번호가 남아 있을 때만 묻는다.
     */
    private List<Map<String, Object>> prompts(Long mid, int next, List<FixedSet> mine) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int round = next; round >= Math.max(1, next - 1); round--) {
            final int r = round;
            List<FixedSet> active = mine.stream().filter(f -> f.activeIn(r)).toList();
            if (active.isEmpty() || checks.findByMemberIdAndRound(mid, r).isPresent()) continue;
            Set<List<Integer>> saved = new HashSet<>();
            for (Ticket t : tickets.findByMemberIdAndRound(mid, r)) saved.add(t.numbers());
            long missing = active.stream().filter(f -> !saved.contains(f.numbers())).count();
            if (missing == 0) continue;
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("round", r);
            p.put("count", active.size());
            p.put("missing", missing);
            p.put("drawn", r < next);
            out.add(p);
        }
        return out;
    }

    // ---------- 등록·수정·삭제 ----------

    @Transactional
    public synchronized Map<String, Object> add(String username, AddRequest req) {
        Long mid = memberId(username);
        List<Integer> sorted = TicketService.validate(req == null ? null : req.numbers());
        String memo = cleanMemo(req.memo());
        List<FixedSet> mine = fixedSets.findByMemberIdOrderByIdAsc(mid);
        if (mine.size() >= MAX_FIXED) throw new IllegalArgumentException("고정 번호는 " + MAX_FIXED + "줄까지 등록할 수 있어요.");
        if (mine.stream().anyMatch(f -> f.numbers().equals(sorted))) throw new IllegalArgumentException("이미 등록한 고정 번호입니다: " + sorted);
        if (fixedSets.findAll().stream().anyMatch(f -> f.numbers().equals(sorted))) {
            throw new IllegalArgumentException("다른 회원이 이미 고정 번호로 쓰고 있는 조합입니다: " + sorted + " (한 조합은 한 명만 고정할 수 있어요)");
        }
        int next = nextRound();
        if (tickets.findByRound(next).stream().anyMatch(t -> t.numbers().equals(sorted) && !t.getMemberId().equals(mid))) {
            throw new IllegalArgumentException(next + "회에 다른 회원이 이미 저장한 조합이라 고정할 수 없어요: " + sorted);
        }

        // 고정 번호가 바뀌면 이번 회차 질문을 다시 띄운다 (안 샀다고 답했으면 선점도 다시 시작)
        checks.deleteByMemberIdAndRound(mid, next);
        TicketService.SlotUsage u = ticketService.slotUsage(mid, next);
        if (u.costs(sorted) && !myTicket(mid, next, sorted) && u.used() + 1 > u.limit()) {
            throw new IllegalArgumentException(next + "회 선점 슬롯이 모자라요 (" + u.used() + " / " + u.limit()
                    + "줄 사용). 고정 번호도 한 줄에 한 슬롯을 씁니다.");
        }
        FixedSet f = fixedSets.save(new FixedSet(mid, sorted, next, memo));
        return Map.of("message", next + "회부터 매주 " + sorted + " 조합을 선점합니다.", "id", f.getId());
    }

    private boolean myTicket(Long mid, int round, List<Integer> sorted) {
        return tickets.findByMemberIdAndRound(mid, round).stream().anyMatch(t -> t.numbers().equals(sorted));
    }

    private FixedSet own(String username, Long id) {
        FixedSet f = fixedSets.findById(id).orElseThrow(() -> new NoSuchElementException("이미 지워진 고정 번호입니다."));
        if (!f.getMemberId().equals(memberId(username))) throw new SecurityException("본인 고정 번호만 바꿀 수 있습니다.");
        return f;
    }

    @Transactional
    public void updateMemo(String username, Long id, String memo) {
        own(username, id).setMemo(cleanMemo(memo));
    }

    /** 고정 번호를 지우면 선점이 바로 풀린다. 이미 저장한 회차 번호는 그대로 둔다. */
    @Transactional
    public void delete(String username, Long id) {
        fixedSets.delete(own(username, id));
    }

    // ---------- 회차 확인 ----------

    /**
     * "round회도 고정 번호로 샀나요?"에 답한다.
     * purchased = true: 그 회차에 아직 저장하지 않은 고정 번호를 저장한다 (선점 중이던 슬롯이라 슬롯이 더 들지 않는다).
     * purchased = false: 그 회차 선점을 풀어 다른 회원이 쓸 수 있게 한다.
     */
    @Transactional
    public synchronized Map<String, Object> answer(String username, int round, boolean purchased) {
        Long mid = memberId(username);
        int next = nextRound();
        if (round != next && round != next - 1) throw new IllegalArgumentException("다음 회차나 바로 지난 회차만 답할 수 있어요.");
        List<FixedSet> active = fixedSets.findByMemberIdOrderByIdAsc(mid).stream().filter(f -> f.activeIn(round)).toList();
        if (active.isEmpty()) throw new IllegalArgumentException(round + "회에 쓰는 고정 번호가 없습니다.");
        if (checks.findByMemberIdAndRound(mid, round).isPresent()) throw new IllegalArgumentException(round + "회는 이미 답했어요.");

        int saved = 0;
        List<List<Integer>> skipped = new ArrayList<>();
        if (purchased) {
            List<Ticket> existing = tickets.findByMemberIdAndRound(mid, round);
            Set<List<Integer>> mine = new HashSet<>();
            for (Ticket t : existing) mine.add(t.numbers());
            Set<List<Integer>> others = new HashSet<>();
            for (Ticket t : tickets.findByRound(round)) if (!t.getMemberId().equals(mid)) others.add(t.numbers());
            int room = TicketService.MAX_PER_ROUND - existing.size();
            for (FixedSet f : active) {
                if (mine.contains(f.numbers())) continue;
                if (others.contains(f.numbers()) || saved >= room) { skipped.add(f.numbers()); continue; }
                tickets.save(new Ticket(mid, round, f.numbers(), TicketService.FIXED_CASE, null,
                        f.getMemo() == null ? DEFAULT_MEMO : f.getMemo()));
                saved++;
            }
        }
        checks.save(new FixedCheck(mid, round, purchased));

        String message = !purchased
                ? round + "회는 고정 번호를 사지 않은 것으로 기록했어요. 이 회차 선점은 풀렸습니다."
                : skipped.isEmpty()
                ? round + "회 고정 번호 " + saved + "줄을 저장했어요."
                : round + "회 고정 번호 " + saved + "줄을 저장했어요. 다른 회원이 먼저 저장한 " + skipped.size() + "줄은 저장하지 못했어요.";
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", message);
        out.put("saved", saved);
        out.put("skipped", skipped);
        return out;
    }
}
