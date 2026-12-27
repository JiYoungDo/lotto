package com.example.lotto;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 회차마다 "이번 회차도 고정 번호로 샀나요?"에 대한 회원의 답 (회원·회차마다 하나) */
@Entity
@Table(name = "fixed_check",
        uniqueConstraints = @UniqueConstraint(name = "uk_fixed_check", columnNames = {"memberId", "round"}))
public class FixedCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long memberId;

    @Column(nullable = false)
    private int round;

    private boolean purchased;              // true = 샀음 (번호를 그 회차에 저장), false = 이번엔 안 삼 (선점 풀림)

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected FixedCheck() {}

    public FixedCheck(Long memberId, int round, boolean purchased) {
        this.memberId = memberId;
        this.round = round;
        this.purchased = purchased;
        this.createdAt = LocalDateTime.now(Member.ZONE);
    }

    public Long getMemberId() { return memberId; }
    public int getRound() { return round; }
    public boolean isPurchased() { return purchased; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
