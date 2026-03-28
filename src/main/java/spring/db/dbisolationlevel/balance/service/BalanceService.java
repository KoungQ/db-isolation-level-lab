package spring.db.dbisolationlevel.balance.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import spring.db.dbisolationlevel.balance.repository.BalanceRepository;

@Service
@RequiredArgsConstructor
public class BalanceService {

    private final BalanceRepository balanceRepository;

    public int getAvailableCash(long accountId) {
        return balanceRepository.findAvailableCashByAccountId(accountId);
    }

    public void updateAvailableCash(long accountId, int availableCash) {
        balanceRepository.updateAvailableCash(accountId, availableCash);
    }
}
