package com.example.lotto;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 회원이 매주 같은 번호로 사는 조합 (고정 번호).
 * startRound 회차부터 매 회차 이 조합을 선점한다: 다른 회원은 저장·생성할 수 없고 조합 현황에서도 소진으로 센다.
 * 그 회차에 "이번엔 안 샀어요"라고 답하면(FixedCheck.purchased = false) 그 회차 선점은 풀린다.
 * 한 조합은 한 명만 고정할 수 있다.
 */
@Entity
@Table(name = "fixed_set",
        indexes = @Index(columnList = "memberId"),
        uniqueConstraints = @UniqueConstraint(name = "uk_fixed_numbers", columnNames = {"n1", "n2", "n3", "n4", "n5", "n6"}))
public class FixedSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long memberId;

    private int n1, n2, n3, n4, n5, n6;      // 오름차순

    @Column(nullable = false)
    private int startRound;                 // 이 회차부터 선점

    @Column(length = 50)
    private String memo;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected FixedSet() {}

    public FixedSet(Long memberId, List<Integer> sorted, int startRound, String memo) {
        this.memberId = memberId;
        this.n1 = sorted.get(0); this.n2 = sorted.get(1); this.n3 = sorted.get(2);
        this.n4 = sorted.get(3); this.n5 = sorted.get(4); this.n6 = sorted.get(5);
        this.startRound = startRound;
        this.memo = memo;
        this.createdAt = LocalDateTime.now(Member.ZONE);
    }

    public Long getId() { return id; }
    public Long getMemberId() { return memberId; }
    public List<Integer> numbers() { return List.of(n1, n2, n3, n4, n5, n6); }
    public int getStartRound() { return startRound; }
    public String getMemo() { return memo; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setMemo(String memo) { this.memo = memo; }
    /** 그 회차에 이 고정 번호가 쓰이는지 (등록한 회차부터) */
    public boolean activeIn(int round) { return round >= startRound; }
}
