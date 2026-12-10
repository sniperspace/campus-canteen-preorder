package com.campus.canteen.repo;

import com.campus.canteen.domain.WalletTxn;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WalletTxnRepository extends JpaRepository<WalletTxn, Long> {
    List<WalletTxn> findTop20ByUserIdOrderByCreatedAtDesc(Long userId);
}
