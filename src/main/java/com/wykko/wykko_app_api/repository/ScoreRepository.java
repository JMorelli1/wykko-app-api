package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.Score;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScoreRepository extends JpaRepository<Score, Long> {
    @EntityGraph(attributePaths = "entry")
    List<Score> findByEventIdOrderByEntryIdAscJudgeChairNumberAsc(Long eventId);

    Optional<Score> findByEventIdAndEntryIdAndJudgeChairNumber(Long eventId, Long entryId, int judgeChairNumber);

    boolean existsByEventIdIn(Collection<Long> eventIds);
}
