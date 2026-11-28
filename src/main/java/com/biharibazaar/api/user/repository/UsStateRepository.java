package com.biharibazaar.api.user.repository;

import com.biharibazaar.api.user.domain.UsState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UsStateRepository extends JpaRepository<UsState, String> {

    List<UsState> findAllByOrderByNameAsc();
}
