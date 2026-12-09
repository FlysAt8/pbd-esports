
package com.pbd.esports.service;

import com.pbd.esports.dto.ApplicationDto;
import com.pbd.esports.entity.Application;
import com.pbd.esports.entity.Team;
import com.pbd.esports.entity.Tournament;
import com.pbd.esports.repository.ApplicationRepository;
import com.pbd.esports.repository.TeamRepository;
import com.pbd.esports.repository.TournamentRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;

@Service
public class ApplicationService {

    private static final int MAX_APPLICATIONS_PER_MINUTE = 3;

    private final ApplicationRepository applicationRepository;
    private final TeamRepository teamRepository;
    private final TournamentRepository tournamentRepository;
    private final StringRedisTemplate redisTemplate;
    private final TeamRankingService teamRankingService;

    public ApplicationService(ApplicationRepository applicationRepository,
                              TeamRepository teamRepository,
                              TournamentRepository tournamentRepository,
                              StringRedisTemplate redisTemplate,
                              TeamRankingService teamRankingService) {
        this.applicationRepository = applicationRepository;
        this.teamRepository = teamRepository;
        this.tournamentRepository = tournamentRepository;
        this.redisTemplate = redisTemplate;
        this.teamRankingService = teamRankingService;
    }

    @Transactional
    public ApplicationDto createApplication(Long teamId, Long tournamentId) {
        Team team = teamRepository.findById(teamId).orElseThrow();
        Tournament tournament = tournamentRepository.findById(tournamentId).orElseThrow();

        String key = "applications:limit:team:" + teamId;

        redisTemplate.opsForValue()
                .setIfAbsent(key, "0", Duration.ofMinutes(1));

        Long count = redisTemplate.opsForValue().increment(key);

        if (count != null && count > MAX_APPLICATIONS_PER_MINUTE) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Application limit exceeded: maximum 3 per minute per team"
            );
        }

        Application app = new Application();
        app.setTeam(team);
        app.setTournament(tournament);
        app.setStatus("PENDING");

        Application saved = applicationRepository.saveAndFlush(app);

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        teamRankingService.increment(teamId);
                    }
                }
        );

        return new ApplicationDto(
                saved.getId(),
                saved.getTeam().getName(),
                saved.getTournament().getTitle(),
                saved.getStatus(),
                saved.getSeedNumber(),
                saved.getAppliedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<Application> findAll() {
        return applicationRepository.findAll();
    }
}
