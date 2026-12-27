package com.example.lotto;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** 마이페이지: 가설별 번호 생성, 구매 번호 저장·관리, 추첨 결과 비교 */
@Service
public class TicketService {

    public static final int MAX_PER_ROUND = 100;   // 한 회차에 저장할 수 있는 최대 줄 수 (1인 구매 한도 10만 원 = 100게임)
                                                   // 다음 회차는 기본 RewardService.BASE 줄에서 출석·게임 보상으로 늘어난다
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TicketRepository tickets;
    private final DrawRepository draws;
    private final MemberRepository members;
    private final AnalysisService analysis;
    private final RewardService rewards;
    private final GeneratedSetRepository generated;
    private final FixedSetRepository fixedSets;
    private final FixedCheckRepository fixedChecks;

    /** 고정 번호로 저장한 줄의 출처 (caseNo) */
    public static final int FIXED_CASE = -1;

    public TicketService(TicketRepository tickets, DrawRepository draws, MemberRepository members, AnalysisService analysis,
                         RewardService rewards, GeneratedSetRepository generated,
                         FixedSetRepository fixedSets, FixedCheckRepository fixedChecks) {
        this.fixedSets = fixedSets;
        this.fixedChecks = fixedChecks;
        this.rewards = rewards;
        this.generated = generated;
        this.tickets = tickets;
        this.draws = draws;
        this.members = members;
        this.analysis = analysis;
    }

    public record SaveRequest(Integer round, List<List<Integer>> sets, Integer caseNo, Double conf, String memo) {}

    private Long memberId(String username) {
        return members.findByUsername(username).orElseThrow(() -> new NoSuchElementException("회원을 찾을 수 없습니다.")).getId();
    }

    /** 그 회차에 누군가 이미 저장했거나 고정 번호로 선점한 조합들 */
    private Set<List<Integer>> takenSets(int round) {
        return takenSets(round, null);
    }

    /** exceptMember의 고정 번호는 빼고 센다 (본인 고정 번호는 본인이 저장할 수 있으니까) */
    private Set<List<Integer>> takenSets(int round, Long exceptMember) {
        Set<List<Integer>> out = new HashSet<>();
        for (Ticket t : tickets.findByRound(round)) out.add(t.numbers());
        for (FixedSet f : reservedFixed(round)) if (!f.getMemberId().equals(exceptMember)) out.add(f.numbers());
        return out;
    }

    /**
     * 그 회차에 선점 중인 고정 번호: 그 회차부터 쓰는 고정 번호 중, 회원이 "이번엔 안 샀어요"라고 답하지 않은 것.
     * 아직 답하지 않았거나 샀다고 답했으면 선점이 유지된다.
     */
    List<FixedSet> reservedFixed(int round) {
        Set<Long> declined = new HashSet<>();
        for (FixedCheck c : fixedChecks.findByRoundAndPurchasedFalse(round)) declined.add(c.getMemberId());
        return fixedSets.findByStartRoundLessThanEqual(round).stream().filter(f -> !declined.contains(f.getMemberId())).toList();
    }

    /** 이 회원이 그 회차에 선점 중인 고정 번호 조합 */
    Set<List<Integer>> myReservedFixed(Long memberId, int round) {
        boolean declined = fixedChecks.findByMemberIdAndRound(memberId, round).map(c -> !c.isPurchased()).orElse(false);
        Set<List<Integer>> out = new LinkedHashSet<>();
        if (declined) return out;
        for (FixedSet f : fixedSets.findByMemberIdOrderByIdAsc(memberId)) if (f.activeIn(round)) out.add(f.numbers());
        return out;
    }

    /**
     * 소진된 조합 수: [전체, 케이스1..9] (지금 가운데 번호 기준으로 각 조건을 만족하는 저장 조합 수)
     * 제외 조합과, 사용자가 뺀 번호가 든 조합은 후보에 없으니 소진에서도 뺀다.
     */
    private long[] usedCounts(Collection<List<Integer>> taken, List<Integer> center, List<Integer> high,
                              List<Integer> prev, Set<Long> excluded, Collection<Integer> removed) {
        long[] used = new long[AnalysisService.CASES + 1];
        for (List<Integer> nums : taken) {
            if (AnalysisService.isExcluded(nums, excluded)) continue;
            if (nums.stream().anyMatch(removed::contains)) continue;
            used[0]++;
            int c = AnalysisService.caseOf(nums, center, high, prev);
            if (c > 0) used[c]++;
        }
        return used;
    }

    /** 다음 회차 조합 현황: 가설별 전체·소진·남은 조합 수 (누구나 볼 수 있음) */
    public Map<String, Object> pool(double conf) {
        if (conf < 1 || conf > 99) conf = 60;
        List<Draw> all = draws.findAllByOrderByRoundAsc();
        int round = nextRound(all);
        AnalysisService.NextOutlook next = analysis.outlook(all, conf);
        List<Ticket> saved = tickets.findByRound(round);
        Set<List<Integer>> taken = new HashSet<>();
        for (Ticket t : saved) taken.add(t.numbers());
        Set<List<Integer>> fixedOnly = new HashSet<>();     // 아직 저장되지 않고 고정 번호로만 선점된 조합
        for (FixedSet f : reservedFixed(round)) if (taken.add(f.numbers())) fixedOnly.add(f.numbers());

        List<Integer> center = next == null ? List.of() : next.center();
        List<Integer> high = next == null ? List.of() : next.high();
        List<Integer> prev = next == null ? List.of() : next.prevNumbers();
        Set<Long> excluded = AnalysisService.excludedMasks(all);
        long[] totals = AnalysisService.candidatesAvoiding(center, high, prev, Set.of(), excluded);
        long[] used = usedCounts(taken, center, high, prev, excluded, Set.of());

        List<Map<String, Object>> cases = new ArrayList<>();
        cases.add(poolRow(0, totals[0], used[0]));
        for (int c = 1; c <= AnalysisService.CASES; c++) cases.add(poolRow(c, next == null ? 0 : totals[c], used[c]));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("round", round);
        out.put("conf", conf);
        out.put("centerSize", center.size());
        out.put("highSize", high.size());
        out.put("savedTickets", saved.size());
        out.put("savers", saved.stream().map(Ticket::getMemberId).distinct().count());
        out.put("fixedReserved", fixedOnly.size());   // 고정 번호로 선점된 (아직 저장 전) 조합 수
        out.put("cases", cases);
        return out;
    }

    private static Map<String, Object> poolRow(int caseNo, long total, long used) {
        return Map.of("caseNo", caseNo, "total", total, "used", used, "remaining", Math.max(0, total - used));
    }

    private int nextRound(List<Draw> all) {
        return all.isEmpty() ? 1 : all.get(all.size() - 1).getRound() + 1;
    }

    // ---------- 번호 생성 ----------

    /** 번호를 만들 조건: 가설·신뢰구간·사용자가 뺀 번호로 정한 번호판과 후보 수 */
    private record Setup(int round, int caseNo, double conf, List<Integer> center, List<Integer> high, List<Integer> prev,
                         List<Integer> usable, List<Integer> removed, long candidates, long used,
                         Set<Long> excluded, Set<List<Integer>> taken) {
        long remaining() { return Math.max(0, candidates - used); }

        Map<String, Object> toMap() {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("round", round);
            out.put("caseNo", caseNo);
            out.put("conf", conf);
            out.put("candidates", candidates);
            out.put("used", used);
            out.put("remaining", remaining());
            out.put("probability", candidates / 8_145_060.0);   // 무작위로 나온 당첨 번호가 이 가설에 들어갈 확률
            out.put("center", center);
            out.put("high", high);         // 많은 쪽 양끝 번호
            out.put("prevNumbers", prev);
            out.put("shape", caseNo == 0 ? null : AnalysisService.SHAPES[caseNo - 1]);   // {직전, 가운데, 많은 양끝} 개수
            out.put("usable", usable);     // 이 가설의 조합에 들어갈 수 있는 번호 (뺀 번호 포함)
            out.put("removed", removed);   // 사용자가 뺀 번호
            return out;
        }
    }

    /**
     * 가설별로 조합에 들어갈 수 있는 번호: 0은 전체,
     * 1~9는 그 가설이 쓰는 묶음(직전 회차 번호 / 직전 회차를 뺀 가운데 번호 / 직전 회차를 뺀 많은 양끝 번호)의 번호
     */
    private static List<Integer> usableNumbers(int caseNo, List<Integer> center, List<Integer> high, List<Integer> prev) {
        List<Integer> out = new ArrayList<>();
        int[] shape = caseNo == 0 ? null : AnalysisService.SHAPES[caseNo - 1];
        for (int n = 1; n <= 45; n++) {
            boolean ok = shape == null
                    || (prev.contains(n) ? shape[0] > 0
                    : center.contains(n) ? shape[1] > 0
                    : high.contains(n) && shape[2] > 0);
            if (ok) out.add(n);
        }
        return out;
    }

    private Setup setup(int caseNo, double conf, Collection<Integer> removedIn) {
        if (conf < 1 || conf > 99) throw new IllegalArgumentException("신뢰구간은 1~99 사이입니다.");
        if (caseNo < 0 || caseNo > AnalysisService.CASES) {
            throw new IllegalArgumentException("가설은 0(무작위) 또는 1~" + AnalysisService.CASES + " 입니다.");
        }
        Set<Integer> removed = new TreeSet<>(removedIn == null ? List.of() : removedIn);
        if (removed.stream().anyMatch(n -> n == null || n < 1 || n > 45)) throw new IllegalArgumentException("뺄 번호는 1~45 사이여야 합니다.");

        List<Draw> all = draws.findAllByOrderByRoundAsc();
        AnalysisService.NextOutlook next = analysis.outlook(all, conf);
        if (next == null && caseNo != 0) throw new IllegalArgumentException("회차 데이터가 없어 가설로 만들 수 없습니다.");

        List<Integer> center = next == null ? List.of() : next.center();
        List<Integer> high = next == null ? List.of() : next.high();
        List<Integer> prev = next == null ? List.of() : next.prevNumbers();
        Set<Long> excluded = AnalysisService.excludedMasks(all);   // 과거 당첨 조합 + 모양 조합
        long candidates = AnalysisService.candidatesAvoiding(center, high, prev, removed, excluded)[caseNo];

        // 이미 다른 회원(또는 내)가 저장한 조합은 소진된 것으로 본다
        int round = nextRound(all);
        Set<List<Integer>> taken = takenSets(round);
        long used = usedCounts(taken, center, high, prev, excluded, removed)[caseNo];
        return new Setup(round, caseNo, conf, center, high, prev, usableNumbers(caseNo, center, high, prev),
                new ArrayList<>(removed), candidates, used, excluded, taken);
    }

    /** 번호판 미리보기: 가설에 쓰는 번호와, 뺀 번호를 반영한 후보·남은 조합 수 */
    public Map<String, Object> options(int caseNo, double conf, Collection<Integer> removed) {
        return setup(caseNo, conf, removed).toMap();
    }

    public Map<String, Object> generate(int caseNo, int count, double conf) {
        return generate(caseNo, count, conf, List.of());
    }

    public Map<String, Object> generate(int caseNo, int count, double conf, Collection<Integer> removed) {
        if (count < 1 || count > 10) throw new IllegalArgumentException("한 번에 1~10줄까지 만들 수 있습니다.");
        Setup s = setup(caseNo, conf, removed);
        if (s.candidates() == 0) {
            throw new IllegalArgumentException(s.removed().isEmpty()
                    ? "지금 기준으로는 이 가설을 만족하는 조합이 없습니다. 신뢰구간을 바꿔 보세요."
                    : "뺀 번호가 많아 이 가설을 만족하는 조합이 없습니다. 번호를 몇 개 되돌려 보세요.");
        }
        if (s.remaining() == 0) throw new IllegalArgumentException("이 가설의 조합이 모두 소진되었습니다. 다른 가설을 골라 보세요.");

        // 저장된 조합·제외 조합은 빼고, 서로 다른 조합으로 count개
        Set<List<Integer>> sets = new LinkedHashSet<>();
        int target = (int) Math.min(count, s.remaining());
        for (int tries = 0; sets.size() < target && tries < 5000; tries++) {
            List<Integer> nums = NumberGenerator.generate(caseNo, s.center(), s.high(), s.prev(), s.removed(), RANDOM);
            if (!s.taken().contains(nums) && !AnalysisService.isExcluded(nums, s.excluded())) sets.add(nums);
        }
        Map<String, Object> out = s.toMap();
        out.put("sets", new ArrayList<>(sets));
        return out;
    }

    /**
     * 그 회차 선점 슬롯 사용량. 만든 번호는 저장하지 않아도 한 줄에 한 슬롯을 쓰고(같은 조합을 또 만들어도 따로 센다),
     * 만든 번호를 저장할 때는 더 쓰지 않는다. 직접 입력처럼 만든 적 없는 번호를 저장하면 한 줄에 한 슬롯을 쓴다.
     * 선점 중인 고정 번호는 저장 여부와 상관없이 한 줄에 한 슬롯을 쓰고, 저장할 때 더 쓰지 않는다.
     */
    record SlotUsage(int limit, int generated, int manual, int fixed, Set<List<Integer>> generatedSets, Set<List<Integer>> fixedSets) {
        int used() { return generated + manual + fixed; }
        int left() { return Math.max(0, limit - used()); }
        /** 이 조합을 저장할 때 슬롯이 더 드는지 (만든 번호도, 고정 번호도 아니면 든다) */
        boolean costs(List<Integer> sorted) { return !generatedSets.contains(sorted) && !fixedSets.contains(sorted); }
    }

    SlotUsage slotUsage(Long memberId, int round) {
        List<GeneratedSet> gens = generated.findByMemberIdAndRound(memberId, round);
        Set<List<Integer>> genSets = new HashSet<>();
        for (GeneratedSet g : gens) genSets.add(g.numbers());
        Set<List<Integer>> fixed = myReservedFixed(memberId, round);
        int manual = (int) tickets.findByMemberIdAndRound(memberId, round).stream()
                .filter(t -> !genSets.contains(t.numbers()) && !fixed.contains(t.numbers())).count();
        int fixedCount = (int) fixed.stream().filter(n -> !genSets.contains(n)).count();
        return new SlotUsage(rewards.limit(memberId, round), gens.size(), manual, fixedCount, genSets, fixed);
    }

    /**
     * 회원 번호 만들기: 다음 회차에 남은 선점 슬롯만큼만 만들 수 있고, 만든 줄은 저장하지 않아도 슬롯을 쓴다.
     * 슬롯을 다 쓰면 만들기 자체가 막히고, 출석·게임 보상으로 슬롯이 늘면 다시 만들 수 있다.
     */
    @Transactional
    public synchronized Map<String, Object> generateFor(String username, int caseNo, int count, double conf, Collection<Integer> removed) {
        if (count < 1 || count > 10) throw new IllegalArgumentException("한 번에 1~10줄까지 만들 수 있습니다.");
        Long mid = memberId(username);
        int round = rewards.nextRound();
        SlotUsage u = slotUsage(mid, round);
        if (u.left() == 0) {
            throw new IllegalArgumentException(round + "회 선점 슬롯 " + u.limit() + "줄을 모두 썼어요. 출석 체크나 미니 게임 목표 점수로 슬롯을 늘리면 더 만들 수 있어요.");
        }
        if (count > u.left()) {
            throw new IllegalArgumentException(round + "회에는 남은 선점 슬롯 " + u.left() + "줄까지만 만들 수 있어요.");
        }
        Map<String, Object> out = generate(caseNo, count, conf, removed);
        @SuppressWarnings("unchecked")
        List<List<Integer>> sets = (List<List<Integer>>) out.get("sets");
        Double c = caseNo == 0 ? null : conf;
        for (List<Integer> nums : sets) generated.save(new GeneratedSet(mid, round, nums, caseNo, c));
        out.put("slotLimit", u.limit());
        out.put("slotUsed", u.used() + sets.size());
        out.put("slotsLeft", u.left() - sets.size());
        return out;
    }

    // ---------- 저장·수정·삭제 ----------

    @Transactional
    public int save(String username, SaveRequest req) {
        Long mid = memberId(username);
        int next = nextRound(draws.findAllByOrderByRoundAsc());
        int round = req.round() == null ? next : req.round();
        if (round < 1 || round > next) throw new IllegalArgumentException("회차는 1~" + next + "회 사이로 입력하세요.");
        if (req.sets() == null || req.sets().isEmpty()) throw new IllegalArgumentException("저장할 번호를 고르세요.");
        if (req.sets().size() > 10) throw new IllegalArgumentException("한 번에 10줄까지 저장할 수 있습니다.");
        Integer caseNo = req.caseNo();
        if (caseNo != null && (caseNo < 0 || caseNo > AnalysisService.CASES)) throw new IllegalArgumentException("가설 번호가 올바르지 않습니다.");
        String memo = req.memo() == null ? null : req.memo().strip();
        if (memo != null && memo.length() > 50) throw new IllegalArgumentException("메모는 50자까지 쓸 수 있습니다.");
        if (memo != null && memo.isEmpty()) memo = null;

        List<Ticket> existing = tickets.findByMemberIdAndRound(mid, round);
        if (round == next) {
            // 다음 회차: 만든 번호는 이미 슬롯을 썼으니 그대로 저장, 만든 적 없는 번호만 슬롯을 더 쓴다
            SlotUsage u = slotUsage(mid, round);
            long extra = req.sets().stream().filter(n -> n == null || n.contains(null) || u.costs(n.stream().sorted().toList())).count();
            if (extra > u.left()) {
                throw new IllegalArgumentException(round + "회에는 지금 " + u.limit() + "줄까지 선점할 수 있어요 (만든 번호 포함 " + u.used()
                        + "줄 사용, 남은 " + u.left() + "줄). 출석 체크나 미니 게임 목표 점수로 슬롯을 늘릴 수 있어요.");
            }
        }
        if (existing.size() + req.sets().size() > rewards.limit(mid, round)) {
            throw new IllegalArgumentException(round == next
                    ? round + "회에는 지금 " + rewards.limit(mid, round) + "줄까지 저장할 수 있어요."
                    : "한 회차에는 " + MAX_PER_ROUND + "줄까지 저장할 수 있습니다.");
        }
        Set<List<Integer>> mine = new HashSet<>();
        for (Ticket t : existing) mine.add(t.numbers());
        Set<List<Integer>> taken = takenSets(round, mid);   // 모든 회원이 이 회차에 저장한 조합 + 다른 회원의 고정 번호
        Set<List<Integer>> othersFixed = new HashSet<>();
        for (FixedSet f : reservedFixed(round)) if (!f.getMemberId().equals(mid)) othersFixed.add(f.numbers());

        int saved = 0;
        for (List<Integer> nums : req.sets()) {
            List<Integer> sorted = validate(nums);
            if (mine.contains(sorted)) throw new IllegalArgumentException(round + "회에 이미 저장한 번호입니다: " + sorted);
            if (othersFixed.contains(sorted)) {
                throw new IllegalArgumentException(round + "회에 다른 회원이 매주 고정 번호로 선점한 조합입니다: " + sorted + " (한 조합은 한 명만 가질 수 있어요)");
            }
            if (!taken.add(sorted)) {
                throw new IllegalArgumentException(round + "회에 다른 회원이 이미 저장한 조합입니다: " + sorted + " (한 조합은 한 명만 가질 수 있어요)");
            }
            mine.add(sorted);
            tickets.save(new Ticket(mid, round, sorted, caseNo, req.conf(), memo));
            saved++;
        }
        return saved;
    }

    static List<Integer> validate(List<Integer> n) {
        boolean ok = n != null && n.size() == 6 && n.stream().allMatch(v -> v != null && v >= 1 && v <= 45)
                && new HashSet<>(n).size() == 6;
        if (!ok) throw new IllegalArgumentException("1~45 사이의 서로 다른 번호 6개를 입력하세요.");
        return n.stream().sorted().toList();
    }

    private Ticket own(String username, Long id) {
        Ticket t = tickets.findById(id).orElseThrow(() -> new NoSuchElementException("이미 지워진 번호입니다."));
        if (!t.getMemberId().equals(memberId(username))) throw new SecurityException("본인 번호만 바꿀 수 있습니다.");
        return t;
    }

    @Transactional
    public void updateMemo(String username, Long id, String memo) {
        String m = memo == null ? null : memo.strip();
        if (m != null && m.length() > 50) throw new IllegalArgumentException("메모는 50자까지 쓸 수 있습니다.");
        own(username, id).setMemo(m == null || m.isEmpty() ? null : m);
    }

    @Transactional
    public void delete(String username, Long id) {
        tickets.delete(own(username, id));
    }

    // ---------- 조회 + 결과 ----------

    public Map<String, Object> mine(String username) {
        Long mid = memberId(username);
        List<Draw> all = draws.findAllByOrderByRoundAsc();
        Map<Integer, List<Integer>> drawn = new HashMap<>();
        for (Draw d : all) drawn.put(d.getRound(), d.numbers());
        int next = nextRound(all);

        List<Map<String, Object>> rows = new ArrayList<>();
        // 가설별 성적: [줄 수, 맞힌 개수 합, 3개 이상 맞힌 줄 수, 최고 맞힌 개수]
        Map<String, int[]> perCase = new LinkedHashMap<>();

        for (Ticket t : tickets.findByMemberIdOrderByRoundDescIdAsc(mid)) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", t.getId());
            r.put("round", t.getRound());
            r.put("numbers", t.numbers());
            r.put("caseNo", t.getCaseNo());
            r.put("conf", t.getConf());
            r.put("memo", t.getMemo());
            r.put("createdAt", t.getCreatedAt().format(DT));
            List<Integer> win = drawn.get(t.getRound());
            if (win != null) {
                List<Integer> hit = t.numbers().stream().filter(win::contains).toList();
                r.put("drawn", true);
                r.put("winning", win);
                r.put("matched", hit);
                r.put("matchCount", hit.size());
                r.put("rank", rank(hit.size()));
                int[] s = perCase.computeIfAbsent(caseKey(t.getCaseNo()), k -> new int[4]);
                s[0]++; s[1] += hit.size(); if (hit.size() >= 3) s[2]++; s[3] = Math.max(s[3], hit.size());
            } else {
                r.put("drawn", false);
            }
            rows.add(r);
        }

        List<Map<String, Object>> summary = perCase.entrySet().stream().map(e -> Map.<String, Object>of(
                "key", e.getKey(),
                "tickets", e.getValue()[0],
                "avgMatch", e.getValue()[0] == 0 ? 0 : (double) e.getValue()[1] / e.getValue()[0],
                "wins", e.getValue()[2],
                "best", e.getValue()[3])).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("nextRound", next);
        out.put("maxPerRound", MAX_PER_ROUND);
        SlotUsage u = slotUsage(mid, next);
        out.put("nextLimit", u.limit());          // 다음 회차에 선점할 수 있는 줄 수 (기본 + 보상)
        out.put("nextUsed", u.used());            // 그중 쓴 슬롯 (만든 줄 + 직접 입력으로 저장한 줄)
        out.put("nextGenerated", u.generated());  // 만든 줄 (저장 여부와 상관없이)
        out.put("nextManual", u.manual());        // 만든 적 없이 저장한 줄
        out.put("nextFixed", u.fixed());          // 선점 중인 고정 번호 줄
        out.put("tickets", rows);
        out.put("summary", summary);
        return out;
    }

    static String caseKey(Integer caseNo) {
        return caseNo == null ? "manual" : caseNo == FIXED_CASE ? "fixed" : caseNo == 0 ? "random" : "case" + caseNo;
    }

    /** 맞힌 개수 → 등수 (보너스 번호는 저장하지 않으므로 5개 일치는 2·3등을 구분하지 않음) */
    static String rank(int matched) {
        return switch (matched) {
            case 6 -> "1등";
            case 5 -> "5개 일치 (2·3등)";
            case 4 -> "4등";
            case 3 -> "5등";
            default -> "낙첨";
        };
    }
}
