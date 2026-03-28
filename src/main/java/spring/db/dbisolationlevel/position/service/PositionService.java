package spring.db.dbisolationlevel.position.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import spring.db.dbisolationlevel.position.repository.PositionRepository;

@Service
@RequiredArgsConstructor
public class PositionService {

    private final PositionRepository positionRepository;

    public int getQuantity(long positionId) {
        return positionRepository.findQuantity(positionId);
    }

    public void updateQuantity(long positionId, int quantity) {
        positionRepository.updateQuantity(positionId, quantity);
    }
}
