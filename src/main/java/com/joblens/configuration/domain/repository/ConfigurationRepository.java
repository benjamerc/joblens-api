package com.joblens.configuration.domain.repository;

import com.joblens.configuration.domain.entity.Configuration;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfigurationRepository extends JpaRepository<Configuration, Long> {
}
