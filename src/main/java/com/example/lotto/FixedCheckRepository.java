package com.example.lotto;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FixedCheckRepository extends JpaRepository<FixedCheck, Long> {
    Optional<FixedCheck> findByMemberIdAndRound(Long memberId, int round);
    List<FixedCheck> findByRoundAndPurchasedFalse(int round);
    List<FixedCheck> findByMemberIdOrderByRoundDesc(Long memberId);

    @Modifying
    @Query("delete from FixedCheck c where c.memberId = :memberId and c.round = :round")
    int deleteByMemberIdAndRound(@Param("memberId") Long memberId, @Param("round") int round);

    @Modifying
    @Query("delete from FixedCheck c where c.memberId = :memberId")
    int deleteByMemberId(@Param("memberId") Long memberId);
}
