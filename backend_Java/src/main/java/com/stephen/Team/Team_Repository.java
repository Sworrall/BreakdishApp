package com.stephen.Team;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface Team_Repository extends JpaRepository<Team_Entity, Long> {
    Optional<Team_Entity> findByTeamName(String name);
    Optional<Team_Entity> findByTeamID(String id);
}