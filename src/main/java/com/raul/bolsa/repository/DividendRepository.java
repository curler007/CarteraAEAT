package com.raul.bolsa.repository;

import com.raul.bolsa.domain.Dividend;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DividendRepository extends JpaRepository<Dividend, Long> {

    List<Dividend> findByUserIdOrderByDateAscIdAsc(Long userId);

    Optional<Dividend> findByIdAndUserId(Long id, Long userId);

    void deleteByUserId(Long userId);
}
