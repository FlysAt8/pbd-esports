
package com.pbd.esports.service;

import com.pbd.esports.dto.RegulationDto;
import com.pbd.esports.entity.Regulation;
import com.pbd.esports.repository.RegulationRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

@Service
public class RegulationService {

    private final RegulationRepository regulationRepository;

    public RegulationService(RegulationRepository regulationRepository) {
        this.regulationRepository = regulationRepository;
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "regulations", key = "#tournamentId")
    public RegulationDto getRegulation(Long tournamentId) {

        Regulation regulation = regulationRepository.findById(tournamentId)
                .orElseThrow(() ->
                        new NoSuchElementException("Regulation not found"));

        return new RegulationDto(
                regulation.getTournamentId(),
                regulation.getRulesText(),
                regulation.getMaxTeams()
        );
    }

    @Transactional
    @CacheEvict(cacheNames = "regulations", key = "#tournamentId")
    public RegulationDto updateRegulation(
            Long tournamentId,
            String rulesText,
            Integer maxTeams) {

        Regulation regulation = regulationRepository.findById(tournamentId)
                .orElseThrow(() ->
                        new NoSuchElementException("Regulation not found"));

        regulation.setRulesText(rulesText);
        regulation.setMaxTeams(maxTeams);

        Regulation saved = regulationRepository.save(regulation);

        return new RegulationDto(
                saved.getTournamentId(),
                saved.getRulesText(),
                saved.getMaxTeams()
        );
    }
}
