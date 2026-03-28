package spring.db.dbisolationlevel.balance.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import spring.db.dbisolationlevel.balance.dto.BalanceResponse;
import spring.db.dbisolationlevel.balance.dto.UpdateBalanceRequest;
import spring.db.dbisolationlevel.balance.service.BalanceService;

@RestController
@RequestMapping("/balances")
@RequiredArgsConstructor
public class BalanceController {

    private final BalanceService balanceService;

    @GetMapping("/{accountId}")
    public BalanceResponse getBalance(@PathVariable long accountId) {
        return new BalanceResponse(accountId, balanceService.getAvailableCash(accountId));
    }

    @PutMapping("/{accountId}")
    public BalanceResponse updateAvailableCash(
        @PathVariable long accountId,
        @RequestBody UpdateBalanceRequest request
    ) {
        balanceService.updateAvailableCash(accountId, request.availableCash());
        return new BalanceResponse(accountId, balanceService.getAvailableCash(accountId));
    }
}
