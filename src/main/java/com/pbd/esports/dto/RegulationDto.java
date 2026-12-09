
package com.pbd.esports.dto;

import java.io.Serializable;

public record RegulationDto(
        Long tournamentId,
        String rulesText,
        Integer maxTeams
) implements Serializable {
}
