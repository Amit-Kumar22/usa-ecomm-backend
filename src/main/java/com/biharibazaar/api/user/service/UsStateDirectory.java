package com.biharibazaar.api.user.service;

import com.biharibazaar.api.user.domain.UsState;
import com.biharibazaar.api.user.repository.UsStateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory view of the seeded {@code us_states} table, loaded on first use. The data only changes
 * through migrations, which require a restart.
 */
@Component
@RequiredArgsConstructor
public class UsStateDirectory {

    private final UsStateRepository usStateRepository;
    private volatile Map<String, UsState> statesByCode;

    public Optional<UsState> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(states().get(code));
    }

    public List<UsState> all() {
        return List.copyOf(states().values());
    }

    private Map<String, UsState> states() {
        Map<String, UsState> loaded = statesByCode;
        if (loaded == null) {
            synchronized (this) {
                loaded = statesByCode;
                if (loaded == null) {
                    Map<String, UsState> map = new LinkedHashMap<>();
                    usStateRepository.findAllByOrderByNameAsc().forEach(state -> map.put(state.getCode(), state));
                    loaded = Collections.unmodifiableMap(map);
                    statesByCode = loaded;
                }
            }
        }
        return loaded;
    }
}
