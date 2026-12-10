package com.campus.canteen.web;

import com.campus.canteen.domain.AppUser;
import com.campus.canteen.domain.WalletTxn;
import com.campus.canteen.repo.UserRepository;
import com.campus.canteen.repo.WalletTxnRepository;
import com.campus.canteen.security.AuthContext;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final UserRepository users;
    private final WalletTxnRepository txns;

    public WalletController(UserRepository users, WalletTxnRepository txns) {
        this.users = users;
        this.txns = txns;
    }

    @GetMapping
    public Dtos.WalletView view() {
        Long userId = AuthContext.requireUserId();
        AppUser user = users.findById(userId).orElseThrow();
        List<Dtos.TxnView> history = txns.findTop20ByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(Dtos.TxnView::of).toList();
        return new Dtos.WalletView(user.getWalletBalance(), history);
    }

    /** Mock payment gateway: money appears instantly. Real UPI would be a callback here. */
    @PostMapping("/topup")
    @Transactional
    public Dtos.WalletView topUp(@Valid @RequestBody Dtos.TopUpRequest req) {
        Long userId = AuthContext.requireUserId();
        AppUser user = users.findById(userId).orElseThrow();
        user.setWalletBalance(user.getWalletBalance().add(req.amount()));
        users.save(user);

        WalletTxn txn = new WalletTxn();
        txn.setUser(user);
        txn.setType(WalletTxn.Type.TOPUP);
        txn.setAmount(req.amount());
        txn.setBalanceAfter(user.getWalletBalance());
        txn.setReference("Mock gateway top-up");
        txns.save(txn);

        return new Dtos.WalletView(user.getWalletBalance(),
                txns.findTop20ByUserIdOrderByCreatedAtDesc(userId).stream().map(Dtos.TxnView::of).toList());
    }
}
