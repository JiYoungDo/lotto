package com.example.lotto;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FixedSetRepository extends JpaRepository<FixedSet, Long> {
    List<FixedSet> findByMemberIdOrderByIdAsc(Long memberId);
    List<FixedSet> findByStartRoundLessThanEqual(int round);

    @Modifying
    @Query("delete from FixedSet f where f.memberId = :memberId")
    int deleteByMemberId(@Param("memberId") Long memberId);
}
