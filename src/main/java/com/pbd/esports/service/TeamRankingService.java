
package com.pbd.esports.service;

import com.pbd.esports.dto.TeamRankingDto;
import com.pbd.esports.entity.Team;
import com.pbd.esports.repository.ApplicationRepository;
import com.pbd.esports.repository.TeamRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class TeamRankingService {

    public static final String RANKING_KEY = "teams:ranking";

    private final StringRedisTemplate redisTemplate;
    private final ApplicationRepository applicationRepository;
    private final TeamRepository teamRepository;

    public TeamRankingService(
            StringRedisTemplate redisTemplate,
            ApplicationRepository applicationRepository,
            TeamRepository teamRepository) {
        this.redisTemplate = redisTemplate;
        this.applicationRepository = applicationRepository;
        this.teamRepository = teamRepository;
    }

    // Восстановление рейтинга из PostgreSQL при запуске приложения
    @EventListener(ApplicationReadyEvent.class)
    public void rebuildRanking() {
        redisTemplate.delete(RANKING_KEY);

        List<Object[]> results =
                applicationRepository.countApplicationsByTeam();

        for (Object[] row : results) {
            Long teamId = (Long) row[0];
            Long count = (Long) row[1];

            redisTemplate.opsForZSet().add(
                    RANKING_KEY,
                    teamId.toString(),
                    count.doubleValue()
            );
        }
    }

    // Увеличение рейтинга после успешного создания заявки
    public void increment(Long teamId) {
        redisTemplate.opsForZSet().incrementScore(
                RANKING_KEY,
                teamId.toString(),
                1
        );
    }

    // Получение топ-N команд
    public List<TeamRankingDto> getTop(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("Limit must be positive");
        }

        Set<ZSetOperations.TypedTuple<String>> entries =
                redisTemplate.opsForZSet()
                        .reverseRangeWithScores(RANKING_KEY, 0, limit - 1);

        if (entries == null || entries.isEmpty()) {
            return List.of();
        }

        List<Long> teamIds = entries.stream()
                .map(entry -> Long.valueOf(entry.getValue()))
                .toList();

        Map<Long, Team> teams = new HashMap<>();

        teamRepository.findAllById(teamIds)
                .forEach(team -> teams.put(team.getId(), team));

        List<TeamRankingDto> ranking = new ArrayList<>();
        long position = 1;

        for (ZSetOperations.TypedTuple<String> entry : entries) {
            Long teamId = Long.valueOf(entry.getValue());
            Team team = teams.get(teamId);

            if (team != null) {
                ranking.add(new TeamRankingDto(
                        teamId,
                        team.getName(),
                        Math.round(entry.getScore()),
                        position
                ));
                position++;
            }

        }

        return ranking;
    }

    // Получение позиции конкретной команды
    public TeamRankingDto getTeamPosition(Long teamId) {
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new NoSuchElementException("Team not found"));

        Double score = redisTemplate.opsForZSet()
                .score(RANKING_KEY, teamId.toString());

        Long rank = redisTemplate.opsForZSet()
                .reverseRank(RANKING_KEY, teamId.toString());

        if (score == null || rank == null) {
            return new TeamRankingDto(teamId, team.getName(), 0L, null);
        }

        return new TeamRankingDto(
                teamId,
                team.getName(),
                Math.round(score),
                rank + 1
        );
    }
}
