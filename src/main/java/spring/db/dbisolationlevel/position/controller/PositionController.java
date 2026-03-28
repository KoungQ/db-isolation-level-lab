package spring.db.dbisolationlevel.position.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import spring.db.dbisolationlevel.position.dto.PositionResponse;
import spring.db.dbisolationlevel.position.dto.UpdatePositionQuantityRequest;
import spring.db.dbisolationlevel.position.service.PositionService;

@RestController
@RequestMapping("/stock-positions")
@RequiredArgsConstructor
public class PositionController {

    private final PositionService positionService;

    @GetMapping("/{positionId}")
    public PositionResponse getPosition(@PathVariable long positionId) {
        return new PositionResponse(positionId, positionService.getQuantity(positionId));
    }

    @PutMapping("/{positionId}/quantity")
    public PositionResponse updateQuantity(
        @PathVariable long positionId,
        @RequestBody UpdatePositionQuantityRequest request
    ) {
        positionService.updateQuantity(positionId, request.quantity());
        return new PositionResponse(positionId, positionService.getQuantity(positionId));
    }
}
