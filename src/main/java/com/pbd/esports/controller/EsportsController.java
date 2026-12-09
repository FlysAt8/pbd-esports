package com.pbd.esports.controller;

import com.pbd.esports.dto.*;
import com.pbd.esports.service.*;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class EsportsController {

    private final TournamentService tournamentService;
    private final TeamService teamService;
    private final ApplicationService applicationService;
    private final RegulationService regulationService;
    private final TeamRankingService teamRankingService;

    public EsportsController(TournamentService tournamentService,
                             TeamService teamService,
                             ApplicationService applicationService,
                             RegulationService regulationService,
                             TeamRankingService teamRankingService) {
        this.tournamentService = tournamentService;
        this.teamService = teamService;
        this.applicationService = applicationService;
        this.regulationService = regulationService;
        this.teamRankingService = teamRankingService;
    }

    @GetMapping("/tournaments")
    public List<TournamentDto> getTournaments(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) BigDecimal minPrize,
            @RequestParam(required = false) String startDateAfter) {
        LocalDate date = (startDateAfter != null) ? LocalDate.parse(startDateAfter) : null;
        return tournamentService.findTournamentsDynamic(title, minPrize, date);
    }

    @GetMapping("/teams/{id}/players")
    public TeamDto getTeamWithPlayers(@PathVariable Long id) {
        return teamService.findTeamWithPlayers(id)
                .orElseThrow(() -> new RuntimeException("Team not found"));
    }

    @PostMapping("/applications")
    public ApplicationDto createApplication(@RequestParam Long teamId,
                                            @RequestParam Long tournamentId) {
        return applicationService.createApplication(teamId, tournamentId);
    }

    @GetMapping("/tournaments/{id}/regulation")
    public RegulationDto getRegulation(@PathVariable Long id) {
        return regulationService.getRegulation(id);
    }

    @PutMapping("/tournaments/{id}/regulation")
    public RegulationDto updateRegulation(
            @PathVariable Long id,
            @RequestBody RegulationDto dto) {

        return regulationService.updateRegulation(
                id,
                dto.rulesText(),
                dto.maxTeams()
        );
    }

    @GetMapping("/ranking/teams")
    public List<TeamRankingDto> getTeamRanking(
            @RequestParam(defaultValue = "10") int limit) {
        return teamRankingService.getTop(limit);
    }

    @GetMapping("/ranking/teams/{teamId}")
    public TeamRankingDto getTeamPosition(@PathVariable Long teamId) {
        return teamRankingService.getTeamPosition(teamId);
    }
}