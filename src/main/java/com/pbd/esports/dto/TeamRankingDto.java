package com.pbd.esports.dto;

public record TeamRankingDto(
        Long teamId,
        String teamName,
        Long applicationCount,
        Long position
) {
}