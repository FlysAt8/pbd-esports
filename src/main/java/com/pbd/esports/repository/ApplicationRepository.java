package com.pbd.esports.repository;

import com.pbd.esports.entity.Application;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    @Query("""
            SELECT a.team.id, COUNT(a.id)
            FROM Application a
            GROUP BY a.team.id
            """)
    List<Object[]> countApplicationsByTeam();
}